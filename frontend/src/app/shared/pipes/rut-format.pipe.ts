import { Pipe, PipeTransform } from '@angular/core';

@Pipe({ name: 'rutFormat', standalone: true })
export class RutFormatPipe implements PipeTransform {
  transform(value: string | null | undefined): string {
    if (value == null) return '';
    const compact = value.replace(/\./g, '').trim().toUpperCase();
    const match = /^(\d{7,8})-([0-9K])$/.exec(compact);
    if (!match) return value;

    const cuerpo = match[1].replace(/\B(?=(\d{3})+(?!\d))/g, '.');
    return `${cuerpo}-${match[2]}`;
  }
}
