/** The limits every hosted run has. They match RunCaps.HOSTED in meteor-core, which has the final say. */
export const RUN_LIMITS = { users: 500, seconds: 30 * 60 } as const;

export interface PlanCheck {
  /** Why the text can't be saved, or null. */
  error: string | null;
  /** Reasons a run would be refused, so people hear them before they save. */
  warnings: string[];
  load: { users: number; rampUpSeconds: number; holdSeconds: number } | null;
  hosts: string[];
  requests: number;
}

/** Reads the plan someone is editing and says what it would do. The api checks everything again. */
export function checkPlan(text: string): PlanCheck {
  const out: PlanCheck = { error: null, warnings: [], load: null, hosts: [], requests: 0 };
  let plan: Record<string, unknown>;
  try {
    plan = JSON.parse(text);
  } catch (e) {
    const where = /line \d+ column \d+/.exec(e instanceof Error ? e.message : '')?.[0];
    out.error = `This is not valid JSON${where ? ` (look near ${where})` : ''}.`;
    return out;
  }
  const load = plan?.['load'] as Record<string, unknown> | undefined;
  if (load && typeof load === 'object') {
    const number = (v: unknown) => (typeof v === 'number' && isFinite(v) ? v : 0);
    const read = {
      users: number(load['users']),
      rampUpSeconds: number(load['rampUpSeconds']),
      holdSeconds: number(load['holdSeconds']),
    };
    out.load = read;
    if (read.users > RUN_LIMITS.users) {
      out.warnings.push(
        `A run can have at most ${RUN_LIMITS.users} users. This plan asks for ${read.users.toLocaleString('en')}.`,
      );
    }
    if (read.rampUpSeconds + read.holdSeconds > RUN_LIMITS.seconds) {
      out.warnings.push('A run can last at most 30 minutes, counting the ramp-up.');
    }
  }
  const scenarios = Array.isArray(plan?.['scenarios']) ? plan['scenarios'] : [];
  const hosts = new Set<string>();
  for (const scenario of scenarios) {
    for (const step of Array.isArray(scenario?.steps) ? scenario.steps : []) {
      out.requests++;
      try {
        hosts.add(new URL(step.url).host);
      } catch {
        // The api explains a bad address when the plan is saved.
      }
    }
  }
  out.hosts = [...hosts];
  return out;
}
