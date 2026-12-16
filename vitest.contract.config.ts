import { defineConfig } from 'vitest/config';
import path from 'path';

// 실행 중인 백엔드(server/)를 실제로 호출해서, 응답이 프론트의 Zod 스키마를 통과하는지 확인하는 계약 테스트.
// 일반 단위 테스트(vitest.config.ts)와 분리해 서버가 떠 있을 때만 실행한다: npm run test:contract
export default defineConfig({
  resolve: {
    alias: { '@': path.resolve(__dirname, './src') },
  },
  test: {
    include: ['contract/**/*.contract.test.ts'],
    environment: 'node',
    testTimeout: 15000,
    // 사용자 브라우저와 같은 한국 시간대로 Date를 해석한다(모임 일시 왕복 검증)
    env: { TZ: 'Asia/Seoul' },
  },
});
