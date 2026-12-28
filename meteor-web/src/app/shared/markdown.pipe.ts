import { Pipe, PipeTransform } from '@angular/core';
import { marked } from 'marked';

/**
 * Turns Markdown into HTML for [innerHTML]. Angular's sanitizer then strips anything unsafe, such as scripts and
 * event handlers, so AI-written text can't run code in the page.
 */
@Pipe({ name: 'markdown' })
export class MarkdownPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    return value ? (marked.parse(value, { async: false, gfm: true }) as string) : '';
  }
}
