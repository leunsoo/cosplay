export interface RobotsRule {
  allow: boolean;
  pattern: string;
}

export interface RobotsPolicy {
  /** 5xx·네트워크 오류 등으로 robots.txt를 확인할 수 없어 전체 거부 */
  denyAll: boolean;
  rules: RobotsRule[];
  crawlDelaySec?: number;
}

export const ALLOW_ALL: RobotsPolicy = { denyAll: false, rules: [] };
export const DENY_ALL: RobotsPolicy = { denyAll: true, rules: [] };

interface Group {
  agents: string[];
  rules: RobotsRule[];
  crawlDelaySec?: number;
}

/** RFC 9309 기준 robots.txt 파서. UA 토큰 그룹이 있으면 그것, 없으면 `*` 그룹을 쓴다. */
export function parseRobots(text: string, uaToken: string): RobotsPolicy {
  const groups: Group[] = [];
  let current: Group | undefined;
  let lastWasAgent = false;

  for (const rawLine of text.split(/\r?\n/)) {
    const line = rawLine.replace(/#.*$/, '').trim();
    if (!line) continue;
    const idx = line.indexOf(':');
    if (idx < 0) continue;
    const field = line.slice(0, idx).trim().toLowerCase();
    const value = line.slice(idx + 1).trim();

    if (field === 'user-agent') {
      if (!lastWasAgent || !current) {
        current = { agents: [], rules: [] };
        groups.push(current);
      }
      current.agents.push(value.toLowerCase());
      lastWasAgent = true;
      continue;
    }
    lastWasAgent = false;
    if (!current) continue;
    if (field === 'allow' || field === 'disallow') {
      // 빈 Disallow(= 전체 허용)·빈 Allow는 규칙으로 두지 않는다.
      if (value)
        current.rules.push({ allow: field === 'allow', pattern: value });
    } else if (field === 'crawl-delay') {
      const n = Number.parseFloat(value);
      if (Number.isFinite(n) && n >= 0) current.crawlDelaySec = n;
    }
  }

  const token = uaToken.toLowerCase();
  let selected = groups.filter((g) =>
    g.agents.some((a) => a !== '*' && a !== '' && token === a)
  );
  if (selected.length === 0) {
    selected = groups.filter((g) => g.agents.includes('*'));
  }

  const rules = selected.flatMap((g) => g.rules);
  const delays = selected
    .map((g) => g.crawlDelaySec)
    .filter((d): d is number => d !== undefined);
  const policy: RobotsPolicy = { denyAll: false, rules };
  if (delays.length > 0) policy.crawlDelaySec = Math.max(...delays);
  return policy;
}

const regexCache = new Map<string, RegExp>();

function patternToRegex(pattern: string): RegExp {
  let re = regexCache.get(pattern);
  if (re) return re;
  let p = pattern;
  const anchored = p.endsWith('$');
  if (anchored) p = p.slice(0, -1);
  const body = p
    .split('*')
    .map((s) => s.replace(/[.+?^${}()|[\]\\]/g, '\\$&'))
    .join('.*');
  re = new RegExp(`^${body}${anchored ? '$' : ''}`);
  regexCache.set(pattern, re);
  return re;
}

/** 가장 긴 패턴이 우선, 길이가 같으면 Allow 우선. 매칭 규칙이 없으면 허용. */
export function isAllowed(
  policy: RobotsPolicy,
  pathWithQuery: string
): boolean {
  if (policy.denyAll) return false;
  let best: RobotsRule | undefined;
  for (const rule of policy.rules) {
    if (!patternToRegex(rule.pattern).test(pathWithQuery)) continue;
    if (
      !best ||
      rule.pattern.length > best.pattern.length ||
      (rule.pattern.length === best.pattern.length && rule.allow && !best.allow)
    ) {
      best = rule;
    }
  }
  return best ? best.allow : true;
}
