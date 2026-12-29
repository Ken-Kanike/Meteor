import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  AiKeyStatus,
  AiKeys,
  AiProviderName,
  AiStatus,
  Challenge,
  Draft,
  DraftRequest,
  ImportView,
  KeyCheck,
  Inspection,
  Me,
  PairedRunner,
  PlanSummary,
  PlanView,
  Report,
  Run,
  Runner,
  SecondMetrics,
  Target,
  VerificationMethod,
} from './models';

/**
 * Calls the Meteor api. Every path is relative; the auth interceptor adds the Clerk session token, and in
 * production the web host forwards /api to the api.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/v1';

  me(): Observable<Me> {
    return this.http.get<Me>(`${this.base}/me`);
  }

  targets(): Observable<Target[]> {
    return this.http.get<Target[]>(`${this.base}/targets`);
  }

  startVerification(host: string, method: VerificationMethod): Observable<Challenge> {
    return this.http.post<Challenge>(`${this.base}/targets`, { host, method });
  }

  verify(id: string): Observable<Target> {
    return this.http.post<Target>(`${this.base}/targets/${id}/verify`, {});
  }

  removeTarget(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/targets/${id}`);
  }

  plans(): Observable<PlanSummary[]> {
    return this.http.get<PlanSummary[]>(`${this.base}/plans`);
  }

  plan(id: string): Observable<PlanView> {
    return this.http.get<PlanView>(`${this.base}/plans/${id}`);
  }

  createPlan(planJson: string): Observable<PlanView> {
    return this.http.post<PlanView>(`${this.base}/plans`, planJson, {
      headers: { 'Content-Type': 'application/json' },
    });
  }

  updatePlan(id: string, planJson: string, version: number): Observable<PlanView> {
    return this.http.put<PlanView>(`${this.base}/plans/${id}`, planJson, {
      headers: { 'Content-Type': 'application/json', 'If-Match': String(version) },
    });
  }

  removePlan(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/plans/${id}`);
  }

  importJmx(file: File, name: string): Observable<ImportView> {
    const form = new FormData();
    form.append('file', file);
    form.append('name', name);
    return this.http.post<ImportView>(`${this.base}/plans/import`, form);
  }

  inspection(id: string): Observable<Inspection> {
    return this.http.get<Inspection>(`${this.base}/plans/${id}/inspection`);
  }

  exportJmx(id: string): Observable<Blob> {
    return this.http.get(`${this.base}/plans/${id}/export.jmx`, { responseType: 'blob' });
  }

  explain(planId: string): Observable<Report> {
    return this.http.post<Report>(`${this.base}/plans/${planId}/explanation`, {});
  }

  aiStatus(): Observable<AiStatus> {
    return this.http.get<AiStatus>(`${this.base}/ai/status`);
  }

  draftPlan(request: DraftRequest): Observable<Draft> {
    return this.http.post<Draft>(`${this.base}/ai/plan-drafts`, request);
  }

  runners(): Observable<Runner[]> {
    return this.http.get<Runner[]>(`${this.base}/runners`);
  }

  pairRunner(name: string): Observable<PairedRunner> {
    return this.http.post<PairedRunner>(`${this.base}/runners`, { name });
  }

  revokeRunner(id: string): Observable<void> {
    return this.http.delete<void>(`${this.base}/runners/${id}`);
  }

  runs(): Observable<Run[]> {
    return this.http.get<Run[]>(`${this.base}/runs`);
  }

  run(id: string): Observable<Run> {
    return this.http.get<Run>(`${this.base}/runs/${id}`);
  }

  startRun(planId: string, runnerId?: string): Observable<Run> {
    return this.http.post<Run>(`${this.base}/runs`, { planId, runnerId: runnerId ?? null });
  }

  stopRun(id: string): Observable<Run> {
    return this.http.post<Run>(`${this.base}/runs/${id}/stop`, {});
  }

  metrics(id: string, label = 'ALL'): Observable<SecondMetrics[]> {
    return this.http.get<SecondMetrics[]>(`${this.base}/runs/${id}/metrics`, { params: { label } });
  }

  liveUrl(id: string): string {
    return `${this.base}/runs/${id}/live`;
  }

  report(id: string): Observable<Report> {
    return this.http.get<Report>(`${this.base}/runs/${id}/report`);
  }

  writeReport(id: string): Observable<Report> {
    return this.http.post<Report>(`${this.base}/runs/${id}/report`, {});
  }

  aiKeys(): Observable<AiKeys> {
    return this.http.get<AiKeys>(`${this.base}/settings/ai-keys`);
  }

  saveAiKey(provider: AiProviderName, apiKey: string): Observable<AiKeyStatus> {
    return this.http.put<AiKeyStatus>(`${this.base}/settings/ai-keys/${provider}`, { apiKey });
  }

  removeAiKey(provider: AiProviderName): Observable<void> {
    return this.http.delete<void>(`${this.base}/settings/ai-keys/${provider}`);
  }

  checkAiKey(provider: AiProviderName): Observable<KeyCheck> {
    return this.http.post<KeyCheck>(`${this.base}/settings/ai-keys/${provider}/check`, {});
  }
}
