// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { isAllowed, parseRobots } from '../http/robots.ts';

const TOKEN = 'LLOWA-EventBot';

describe('robots parser', () => {
  it('Disallow / Allow 기본 동작', () => {
    const p = parseRobots(
      'User-agent: *\nDisallow: /my/\nAllow: /my/pub',
      TOKEN
    );
    expect(isAllowed(p, '/my/x')).toBe(false);
    expect(isAllowed(p, '/my/pub')).toBe(true);
    expect(isAllowed(p, '/other')).toBe(true);
  });

  it('빈 Disallow는 전체 허용', () => {
    const p = parseRobots('User-agent: *\nDisallow:', TOKEN);
    expect(isAllowed(p, '/anything')).toBe(true);
  });

  it('와일드카드 * 와 $', () => {
    const p = parseRobots(
      'User-agent: *\nDisallow: /events/*/booths?\nDisallow: /*.pdf$',
      TOKEN
    );
    expect(isAllowed(p, '/events/84/booths?x=1')).toBe(false);
    expect(isAllowed(p, '/events/84')).toBe(true);
    expect(isAllowed(p, '/a/b.pdf')).toBe(false);
    expect(isAllowed(p, '/a/b.pdf?x')).toBe(true);
  });

  it('가장 긴 매칭 우선, 동률이면 Allow', () => {
    const p = parseRobots(
      'User-agent: *\nDisallow: /a\nAllow: /a/b\nDisallow: /c\nAllow: /c',
      TOKEN
    );
    expect(isAllowed(p, '/a/b/c')).toBe(true);
    expect(isAllowed(p, '/a/x')).toBe(false);
    expect(isAllowed(p, '/c')).toBe(true);
  });

  it('UA 토큰 그룹이 있으면 * 그룹 대신 사용', () => {
    const txt =
      'User-agent: *\nDisallow: /\n\nUser-agent: llowa-eventbot\nDisallow: /private';
    const p = parseRobots(txt, TOKEN);
    expect(isAllowed(p, '/public')).toBe(true);
    expect(isAllowed(p, '/private/x')).toBe(false);
    const fallback = parseRobots(
      'User-agent: other\nDisallow: /x\n\nUser-agent: *\nDisallow: /y',
      TOKEN
    );
    expect(isAllowed(fallback, '/x')).toBe(true);
    expect(isAllowed(fallback, '/y')).toBe(false);
  });

  it('연속된 User-agent 줄은 같은 그룹, 주석 무시, Crawl-delay 파싱', () => {
    const p = parseRobots(
      'User-agent: a\nUser-agent: *  # all\nCrawl-delay: 5\nDisallow: /z # c',
      TOKEN
    );
    expect(isAllowed(p, '/z')).toBe(false);
    expect(p.crawlDelaySec).toBe(5);
  });
});

describe('parseRobots 그룹 선택 (RFC 9309 제품 토큰 일치)', () => {
  it('짧은 접두어 User-agent 그룹은 우리 봇에 적용하지 않는다', () => {
    const policy = parseRobots(
      'User-agent: L\nDisallow: /\n\nUser-agent: *\nAllow: /',
      TOKEN
    );
    expect(isAllowed(policy, '/events/1')).toBe(true);
  });
});
