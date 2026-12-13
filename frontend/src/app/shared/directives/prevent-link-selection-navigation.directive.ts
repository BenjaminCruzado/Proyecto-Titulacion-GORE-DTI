import { Directive, HostListener } from '@angular/core';

@Directive({ selector: 'a[appPreventLinkSelectionNavigation]', standalone: true })
export class PreventLinkSelectionNavigationDirective {
  @HostListener('click', ['$event'])
  preventNavigationWhenSelecting(event: MouseEvent): void {
    if (event.button !== 0 || !window.getSelection()?.toString().trim()) return;
    event.preventDefault();
    event.stopPropagation();
  }
}
