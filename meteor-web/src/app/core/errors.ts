import { HttpErrorResponse } from '@angular/common/http';

/** Turns an api error into one readable sentence. The api answers with RFC 9457 problem details. */
export function problemText(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const detail = (error.error as { detail?: string } | null)?.detail;
    if (detail) {
      return detail;
    }
    if (error.status === 0) {
      return 'The Meteor api could not be reached. It may be waking up; try again in a minute.';
    }
    return `The api answered ${error.status}.`;
  }
  return 'Something went wrong.';
}
