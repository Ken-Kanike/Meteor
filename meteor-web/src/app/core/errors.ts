import { HttpErrorResponse } from '@angular/common/http';

/** Turns an api error into one readable sentence. The api answers with RFC 9457 problem details. */
export function problemText(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    const detail = (error.error as { detail?: string } | null)?.detail;
    if (detail) {
      return sentence(detail);
    }
    if (error.status === 0) {
      return 'The Meteor server could not be reached. Check your connection and try again.';
    }
    return error.status >= 502 && error.status <= 504
      ? 'The Meteor server did not answer. It may be waking up; try again in a minute.'
      : `The Meteor server answered with an error (${error.status}). Try again in a minute.`;
  }
  return 'Something went wrong.';
}

/** The api writes details in lower case without a full stop; people read them as sentences. */
function sentence(text: string): string {
  const tidy = text.trim().charAt(0).toUpperCase() + text.trim().slice(1);
  return /[.!?]$/.test(tidy) ? tidy : `${tidy}.`;
}
