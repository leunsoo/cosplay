# 행사 수집(ingest) API 계약 — 제안

> 이 문서는 **제안**입니다. 백엔드 구현은 별도 작업이며, 크롤러(`scripts/event-crawler`)는 이 계약에 맞춰 전송만 합니다.

## 개요

- 크롤러는 소스별 레코드(`records`, **병합 전**)를 전송한다. upsert 키는 `source + sourceEventId`.
- **중복 병합은 백엔드 책임**이다. 크롤러 출력 JSON의 `events[].mergeKey`(정규화 제목 + `|` + startDate)는 사람 검토를 돕는 **힌트**일 뿐이며 ingest 본문에는 포함되지 않는다.
- 수집 결과는 자동 공개하지 않는다. 신규 레코드의 초기 상태는 `PENDING_REVIEW`를 제안하며, 관리자 검수 후 공개한다.

## 엔드포인트(예시)

```
POST {EVENT_INGEST_URL}        예: https://api.example.com/internal/events/ingest
Authorization: Bearer {EVENT_INGEST_TOKEN}
Content-Type: application/json
```

## 요청 본문

```json
{
  "generatedAt": "2026-12-16T19:00:00.000Z",
  "records": [
    {
      "source": "comicw",
      "sourceEventId": "430",
      "sourceUrl": "https://comicw.net/c/430",
      "title": "코믹월드 SPRING 2027",
      "startDate": "2027-03-06",
      "endDate": "2027-03-07",
      "category": "종합이벤트",
      "region": "경기도",
      "venue": "일산 킨텍스 제1전시장",
      "isCosplayRelated": true,
      "isOverseas": false,
      "collectedAt": "2026-12-16T19:00:01.000Z",
      "keywords": ["동인행사", "코스프레"]
    }
  ]
}
```

- 필수: `source`(`comicw` | `comicw-official` | `subfes`, 추후 `tourapi`), `sourceEventId`, `sourceUrl`, `title`, `startDate`, `endDate`(YYYY-MM-DD, start ≤ end), `category`, `region`, `venue`(빈 문자열 가능), `isCosplayRelated`, `isOverseas`, `collectedAt`.
- 선택: `address`, `lat`, `lng`, `imageUrl`(원본 URL만, 파일 복사 없음), `officialUrl`, `organizerName`, `keywords`, `status`(`postponed`).
- 소개글(description) 계열 필드는 없다.

## upsert / 멱등성

- 키 `(source, sourceEventId)`가 같으면 갱신, 없으면 `PENDING_REVIEW`로 생성한다.
- 같은 본문을 여러 번 보내도 결과가 같아야 한다(멱등). 병합하지 않은 레코드를 보내므로 소스 하나가 사라져도 다른 소스 레코드가 영향받지 않는다.
- 검수가 끝난 레코드(`APPROVED`/`REJECTED`)의 운영자 수정값은 덮어쓰지 않는 것을 권장한다.

## 응답 / 에러 코드

| 상태 | 의미                                                            |
| ---- | --------------------------------------------------------------- |
| 200  | 처리 완료. 예: `{ "created": 3, "updated": 10, "rejected": 0 }` |
| 400  | 본문 스키마 위반(형식 오류)                                     |
| 401  | 토큰 누락/불일치                                                |
| 403  | 권한 없음                                                       |
| 413  | 본문이 너무 큼(필요하면 크롤러에서 분할 전송 추가)              |
| 429  | 호출 제한                                                       |
| 5xx  | 서버 오류 — 크롤러는 실패로 보고하고 종료 코드 1                |
