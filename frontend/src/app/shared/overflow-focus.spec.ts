import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { OverflowFocus } from './overflow-focus';

@Component({
    imports: [OverflowFocus],
    template: '<div coachOverflowFocus><span>Classement</span></div>',
})
class ScrollFixture {}

describe('OverflowFocus', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('suit les deux axes sans déplacer le focus quand le contenu tient à nouveau', () => {
        let measure!: () => void;
        const disconnect = vi.fn();
        vi.stubGlobal('ResizeObserver', class {
            constructor(callback: () => void) { measure = callback; }
            observe() {}
            disconnect = disconnect;
        });
        const fixture = TestBed.createComponent(ScrollFixture);
        fixture.detectChanges();
        const region: HTMLElement = fixture.nativeElement.querySelector('div');
        const size = { width: 100, height: 100 };
        Object.defineProperties(region, {
            clientWidth: { value: 100 }, clientHeight: { value: 100 },
            scrollWidth: { get: () => size.width }, scrollHeight: { get: () => size.height },
        });
        for (const [width, height, tab] of [[100, 100, -1], [101, 100, 0], [100, 101, 0], [100, 100, -1]]) {
            Object.assign(size, { width, height });
            measure();
            fixture.detectChanges();
            expect(region.tabIndex).toBe(tab);
            if (tab === 0) region.focus();
        }
        expect(document.activeElement).toBe(region);
        disconnect.mockClear();
        fixture.destroy();
        expect(disconnect).toHaveBeenCalled();
    });
});
