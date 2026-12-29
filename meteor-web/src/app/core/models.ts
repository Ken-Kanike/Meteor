/** Shapes returned by the Meteor api. Kept in step with the OpenAPI document the api publishes. */

export interface Me {
  id: string;
  login: string;
  displayName: string | null;
}

export type VerificationMethod = 'DNS' | 'FILE';
export type TargetStatus = 'PENDING' | 'VERIFIED' | 'FAILED';

export interface Target {
  id: string;
  host: string;
  method: VerificationMethod;
  status: TargetStatus;
  verifiedAt: string | null;
  expiresAt: string | null;
  lastCheckedAt: string | null;
}

export interface Challenge {
  target: Target;
  challenge: string;
  instructions: string;
}

export type PlanSource = 'MANUAL' | 'AI' | 'JMX';

export interface PlanSummary {
  id: string;
  name: string;
  source: PlanSource;
  version: number;
  updatedAt: string;
}

export interface PlanView extends PlanSummary {
  planJson: string | null;
}

export interface JmxFinding {
  kind: 'SCRIPT_ELEMENT' | 'SCRIPT_FUNCTION' | 'DYNAMIC_HOST';
  element: string;
  detail: string;
}

export interface Inspection {
  hosts: string[];
  findings: JmxFinding[];
  runsScripts: boolean;
}

export interface ImportView {
  plan: PlanSummary;
  inspection: Inspection;
}

export interface DraftRequest {
  spec: string;
  baseUrl?: string;
  goal?: string;
  users?: number;
  rampUpSeconds?: number;
  holdSeconds?: number;
}

export interface Draft {
  plan: string;
  notes: string[];
  provider: string;
  model: string;
}

export interface AiStatus {
  available: boolean;
  remainingToday: number;
  /** NO_KEY when the person saved no key for that provider, otherwise its circuit state. */
  providers: Record<string, string>;
}

export type AiProviderName = 'gemini' | 'groq';

export interface AiKeyStatus {
  provider: AiProviderName;
  saved: boolean;
  updatedAt: string | null;
}

export interface AiKeys {
  storageReady: boolean;
  keys: AiKeyStatus[];
}

export interface KeyCheck {
  ok: boolean;
  reason: string | null;
}

export interface Runner {
  id: string;
  name: string;
  version: string | null;
  lastSeenAt: string | null;
  active: boolean;
}

export interface PairedRunner {
  runner: Runner;
  token: string;
}

export type RunStatus = 'QUEUED' | 'CLAIMED' | 'RUNNING' | 'STOPPING' | 'DONE' | 'FAILED' | 'CANCELLED';

export interface Run {
  id: string;
  planId: string;
  runnerId: string | null;
  status: RunStatus;
  users: number;
  rampUpSeconds: number;
  holdSeconds: number;
  stopReason: string | null;
  createdAt: string;
  startedAt: string | null;
  endedAt: string | null;
}

export interface SecondMetrics {
  epochSecond: number;
  label: string;
  samples: number;
  errors: number;
  p50Ms: number;
  p90Ms: number;
  p95Ms: number;
  p99Ms: number;
  maxMs: number;
  bytes: number;
}

export interface Report {
  id: string;
  markdown: string;
  model: string;
  facts: string;
  createdAt: string;
}

export const ACTIVE_STATUSES: RunStatus[] = ['QUEUED', 'CLAIMED', 'RUNNING', 'STOPPING'];
