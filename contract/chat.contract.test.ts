import { afterEach, describe, expect, it } from 'vitest';
import { Client, type IMessage } from '@stomp/stompjs';
import {
  ChatRoomDetailDTOSchema,
  ChatRoomListDTOSchema,
  CreateChatRoomBodySchema,
  CreateChatRoomDTOSchema,
  MarkMessagesAsReadBodySchema,
  MarkMessagesAsReadDTOSchema,
  MessageListDTOSchema,
  ResolveChatRoomDTOSchema,
  StompMessagePayloadSchema,
  StompReceivePayloadSchema,
  UploadChatImageDTOSchema,
} from '@/shared/api/endpoints/product-chat';
import { MeetupChatReceivePayloadSchema } from '@/shared/api/endpoints/meetup-chat/meetup-chat-stomp';
import { MeetupChatActiveCountDTOSchema } from '@/shared/api/endpoints/meetup-chat/get-meetup-chat-active-count';
import { MeetupChatMessageListDTOSchema } from '@/shared/api/endpoints/meetup-chat/get-meetup-chat-messages';
import { MeetupChatRoomDTOSchema } from '@/shared/api/endpoints/meetup-chat/get-meetup-chat-room';
import { EventChatReceivePayloadSchema } from '@/shared/api/endpoints/event-chat/event-chat-stomp';
import { EventChatRoomDTOSchema } from '@/shared/api/endpoints/event-chat/get-event-chat-room';
import { EventChatMessageListDTOSchema } from '@/shared/api/endpoints/event-chat/get-event-chat-messages';
import { EventListDTOSchema } from '@/shared/api/endpoints/event/get-events-list';
import type { GroupChatSendPayload } from '@/shared/stomp/use-group-chat';
// 화면이 실제로 쓰는 매퍼까지 통과시켜, 스키마는 맞지만 화면 값이 어긋나는 경우도 잡는다
import {
  mapMessageDTOsToMessages,
  mapMessageDTOToMessage,
  transformChatRoomList,
} from '@/_pages/market/product-chat/model/mapper';
import { mapMeetupChatMessageDTOsToMessages } from '@/_pages/event/meetup-detail/model/mapper';
import { mapEventChatMessageDTOsToMessages } from '@/_pages/event/event-detail/model/mapper';
import { BASE_URL, CookieClient, envelope, loginAsMember } from './support';

// 브라우저와 같은 @stomp/stompjs 클라이언트. SockJS 대신 SockJS 서버의 원시 WebSocket 경로로 붙는다(Node 22 내장 WebSocket).
const WS_URL = `${BASE_URL.replace(/^http/, 'ws')}/ws/chat/websocket`;
const clients: Client[] = [];

function connect(accessToken?: string): Promise<Client> {
  return new Promise((resolve, reject) => {
    const client = new Client({
      webSocketFactory: () => new WebSocket(WS_URL),
      connectHeaders: accessToken
        ? { Authorization: `Bearer ${accessToken}` }
        : {},
      reconnectDelay: 0,
      onConnect: () => resolve(client),
      onStompError: (frame) =>
        reject(new Error(`stomp error: ${frame.headers.message}`)),
      onWebSocketError: () => reject(new Error('websocket error')),
      // 연결 전에 소켓이 닫히면(인증 거부 등) 즉시 실패시킨다. 연결 후에는 resolve가 이미 끝나 무시된다.
      onWebSocketClose: () => reject(new Error('websocket closed')),
    });
    clients.push(client);
    // 서버가 거부도 수락도 하지 않으면 테스트 타임아웃 대신 명확한 메시지로 실패한다.
    setTimeout(() => reject(new Error('connect timeout')), 5000);
    client.activate();
  });
}

function collect(client: Client, destination: string) {
  const received: unknown[] = [];
  let cursor = 0;
  client.subscribe(destination, (m: IMessage) =>
    received.push(JSON.parse(m.body))
  );
  return {
    received,
    /** 아직 꺼내지 않은 다음 메시지를 기다린다. */
    next: async (timeout = 5000) => {
      const start = Date.now();
      while (received.length <= cursor) {
        if (Date.now() - start > timeout)
          throw new Error(`no message on ${destination}`);
        await new Promise((r) => setTimeout(r, 50));
      }
      return received[cursor++];
    },
  };
}

const settle = () => new Promise((r) => setTimeout(r, 300));

afterEach(async () => {
  await Promise.all(clients.splice(0).map((c) => c.deactivate()));
});

describe('채팅 계약 (REST + STOMP, 프론트 Zod 스키마)', () => {
  it('거래 채팅: 방 만들기 → 실시간 메시지 → 목록·내역 → 읽음', async () => {
    const seller = await loginAsMember('판매');
    const buyer = await loginAsMember('구매');

    const product = await seller.browser.request('POST', '/api/v1/products', {
      title: '채팅 계약 상품',
      price: 1000,
      description: '',
      priceNegotiable: false,
      shippingType: 'included',
      standardShipping: 0,
      directTradeEnabled: 'impossible',
      directTradeLocation: '',
      directTradePlace: '',
      mainImageUrl: 'https://img.example/p.webp',
    });
    const productId = product.body.data.id as number;

    const createBody = CreateChatRoomBodySchema.parse({
      productId,
      buyerUuid: buyer.uuid,
      sellerUuid: seller.uuid,
    });
    const created = await buyer.browser.request(
      'POST',
      '/api/v1/chat/rooms',
      createBody
    );
    const roomId = envelope(CreateChatRoomDTOSchema).parse(created.body).data
      .id;

    const resolved = await buyer.browser.request(
      'GET',
      `/api/v1/chat/rooms/resolve?productId=${productId}&buyerUuid=${buyer.uuid}&sellerUuid=${seller.uuid}`
    );
    expect(
      envelope(ResolveChatRoomDTOSchema).parse(resolved.body).data
    ).toEqual({ exists: true, roomId });

    const sellerWs = await connect(seller.browser.accessToken);
    const buyerWs = await connect(buyer.browser.accessToken);
    const room = collect(sellerWs, `/topic/chat.rooms.${roomId}`);
    const sellerList = collect(sellerWs, `/topic/chat.lists.${seller.uuid}`);
    await settle();

    // use-chat-stomp.ts 의 sendMessage와 같은 방식(스키마 검증 후 content-type 없이 publish)
    buyerWs.publish({
      destination: `/app/chat.rooms.${roomId}.send`,
      body: JSON.stringify(
        StompMessagePayloadSchema.parse({
          senderUuid: buyer.uuid,
          message: '구매 가능할까요?',
          type: 'TEXT',
        })
      ),
    });
    const event = StompReceivePayloadSchema.parse(await room.next());
    expect(event.message.senderUuid).toBe(buyer.uuid);
    // use-chat-messages.ts: 판매자 화면에서는 상대(구매자) 말풍선으로 보인다
    expect(mapMessageDTOToMessage(event.message, seller.uuid)).toMatchObject({
      type: 'receiver',
      message: '구매 가능할까요?',
      imageUrl: undefined,
    });
    await sellerList.next();

    const upload = await buyer.browser.request(
      'POST',
      '/api/v1/chat/messages/image-upload-url',
      { filename: 'a.png' }
    );
    const { imageUrl } = envelope(UploadChatImageDTOSchema).parse(
      upload.body
    ).data;
    buyerWs.publish({
      destination: `/app/chat.rooms.${roomId}.send`,
      body: JSON.stringify(
        StompMessagePayloadSchema.parse({
          senderUuid: buyer.uuid,
          message: imageUrl,
          type: 'IMAGE',
        })
      ),
    });
    const image = StompReceivePayloadSchema.parse(await room.next()).message;
    expect(mapMessageDTOToMessage(image, buyer.uuid)).toMatchObject({
      type: 'sender',
      message: undefined,
      imageUrl,
    });

    const list = await seller.browser.request(
      'GET',
      `/api/v1/chat/rooms?userUuid=${seller.uuid}`
    );
    const [summary] = envelope(ChatRoomListDTOSchema).parse(list.body).data;
    expect(summary).toMatchObject({
      roomId,
      unreadCount: 2,
      lastMessageType: 'IMAGE',
    });
    expect(transformChatRoomList([summary])[0]).toMatchObject({
      id: String(roomId),
      productTitle: '채팅 계약 상품',
      thumbnailImage: 'https://img.example/p.webp',
      unreadCount: 2,
    });

    const detail = await seller.browser.request(
      'GET',
      `/api/v1/chat/rooms/${roomId}?userUuid=${seller.uuid}`
    );
    expect(
      envelope(ChatRoomDetailDTOSchema).parse(detail.body).data.opponentUuid
    ).toBe(buyer.uuid);

    const history = await seller.browser.request(
      'GET',
      `/api/v1/chat/messages/room/${roomId}?userUuid=${seller.uuid}`
    );
    const historyDtos = envelope(MessageListDTOSchema).parse(history.body).data;
    expect(historyDtos.map((m) => m.type)).toEqual(['TEXT', 'IMAGE']);
    expect(
      mapMessageDTOsToMessages(historyDtos, seller.uuid).map((m) => m.type)
    ).toEqual(['receiver', 'receiver']);

    const read = await seller.browser.request(
      'PATCH',
      '/api/v1/chat/messages/read',
      MarkMessagesAsReadBodySchema.parse({ roomId, readerUuid: seller.uuid })
    );
    expect(
      envelope(MarkMessagesAsReadDTOSchema).parse(read.body).data.updatedCount
    ).toBe(2);
  });

  it('모임 그룹 채팅: 접속자 수와 실시간 메시지 (use-group-chat.ts)', async () => {
    const host = await loginAsMember('모임장');
    const created = await host.browser.request('POST', '/api/v1/meetups', {
      title: '채팅 계약 모임',
      description: '',
      scheduledAt: `${new Date().getFullYear() + 1}-01-10T05:00:00.000Z`,
      maxMembers: 5,
      location: '서울숲',
      locationDetail: '',
    });
    const meetupId = created.body.data as number;
    const anonymous = new CookieClient();
    envelope(MeetupChatRoomDTOSchema).parse(
      (await anonymous.request('GET', `/api/v1/meetups/${meetupId}/chat/room`))
        .body
    );

    const viewer = await connect(); // 비로그인
    const active = collect(viewer, `/topic/meetups.${meetupId}.chat.active`);
    const messages = collect(viewer, `/topic/meetups.${meetupId}.chat`);
    expect(
      MeetupChatActiveCountDTOSchema.parse(await active.next()).count
    ).toBe(1);

    const hostWs = await connect(host.browser.accessToken);
    collect(hostWs, `/topic/meetups.${meetupId}.chat`);
    expect(
      MeetupChatActiveCountDTOSchema.parse(await active.next()).count
    ).toBe(2);

    const payload: GroupChatSendPayload = {
      senderUuid: host.uuid,
      content: '안녕하세요',
      type: 'TEXT',
    };
    hostWs.publish({
      destination: `/app/meetups.${meetupId}.chat.send`,
      body: JSON.stringify(payload),
    });
    const msg = MeetupChatReceivePayloadSchema.parse(await messages.next());
    expect(msg).toMatchObject({
      meetupId,
      senderUuid: host.uuid,
      content: '안녕하세요',
    });

    const history = await anonymous.request(
      'GET',
      `/api/v1/meetups/${meetupId}/chat/messages?limit=50`
    );
    const historyDtos = envelope(MeetupChatMessageListDTOSchema).parse(
      history.body
    ).data;
    expect(mapMeetupChatMessageDTOsToMessages(historyDtos, host.uuid)).toEqual([
      expect.objectContaining({
        meetupId,
        content: '안녕하세요',
        type: 'TEXT',
        isMyMessage: true,
      }),
    ]);
  });

  it('행사 그룹 채팅: 회원 메시지가 이벤트 스키마로 온다', async () => {
    const member = await loginAsMember('행사');
    const anonymous = new CookieClient();
    const events = envelope(EventListDTOSchema).parse(
      (await anonymous.request('GET', '/api/v1/events')).body
    ).data;
    const eventId = events[0].eventId;
    envelope(EventChatRoomDTOSchema).parse(
      (await anonymous.request('GET', `/api/v1/events/${eventId}/chat/room`))
        .body
    );

    const ws = await connect(member.browser.accessToken);
    const messages = collect(ws, `/topic/events.${eventId}.chat`);
    await settle();
    ws.publish({
      destination: `/app/events.${eventId}.chat.send`,
      body: JSON.stringify({
        senderUuid: member.uuid,
        content: '기대돼요',
        type: 'TEXT',
      } satisfies GroupChatSendPayload),
    });
    expect(
      EventChatReceivePayloadSchema.parse(await messages.next())
    ).toMatchObject({ eventId, content: '기대돼요' });

    const history = await anonymous.request(
      'GET',
      `/api/v1/events/${eventId}/chat/messages?limit=50`
    );
    const mine = mapEventChatMessageDTOsToMessages(
      envelope(EventChatMessageListDTOSchema).parse(history.body).data,
      member.uuid
    ).filter((m) => m.isMyMessage);
    expect(mine).toEqual([
      expect.objectContaining({ eventId, content: '기대돼요', type: 'TEXT' }),
    ]);
  });

  it('같은 방을 동시에 만들어도(더블 클릭) 모두 같은 방을 받는다', async () => {
    const seller = await loginAsMember('동시판매');
    const buyer = await loginAsMember('동시구매');
    const product = await seller.browser.request('POST', '/api/v1/products', {
      title: '동시 생성 상품',
      price: 1000,
      description: '',
      priceNegotiable: false,
      shippingType: 'included',
      standardShipping: 0,
      directTradeEnabled: 'impossible',
      directTradeLocation: '',
      directTradePlace: '',
      mainImageUrl: 'https://img.example/p.webp',
    });
    const body = CreateChatRoomBodySchema.parse({
      productId: product.body.data.id as number,
      buyerUuid: buyer.uuid,
      sellerUuid: seller.uuid,
    });
    const responses = await Promise.all(
      Array.from({ length: 8 }, () =>
        buyer.browser.request('POST', '/api/v1/chat/rooms', body)
      )
    );
    const ids = responses.map(
      (r) => envelope(CreateChatRoomDTOSchema).parse(r.body).data.id
    );
    expect(new Set(ids).size).toBe(1);
  });

  it('잘못된 토큰으로는 연결되지 않는다', async () => {
    // 서버가 ERROR 프레임(또는 소켓 종료)으로 거부해야 한다. 응답이 없어 시간 초과되는 것은 실패로 본다.
    await expect(connect('broken.token.value')).rejects.toThrow(
      /stomp error|websocket closed/
    );
  });
});
