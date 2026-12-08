import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import type { ClubNewsArticle } from '../../../core/club/club-api';
import { ClubJournal } from './club-journal';

describe('ClubJournal', () => {

  let fixture: ComponentFixture<ClubJournal>;
  let component: ClubJournal;

  const articles: ClubNewsArticle[] = [
    {
      id: '1',
      date: '2030-09-05',
      category: 'PERFORMANCE',
      title: 'Martin signe un doublé',
      description: 'Deux buts décisifs.',
      score: {
        homeTeam: 'FC Doudou',
        awayTeam: 'Union Nord',
        homeGoals: 3,
        awayGoals: 1,
      },
    },
    {
      id: '2',
      date: '2030-08-28',
      category: 'RECORD',
      title: 'Nouveau record',
      description: 'Dix victoires consécutives.',
    },
    {
      id: '3',
      date: '2030-08-18',
      category: 'TROPHY',
      title: 'Un nouveau trophée',
      description: 'Le club remporte la Coupe nationale.',
    },
  ];

  beforeEach(async () => {

    await TestBed.configureTestingModule({
      imports: [ClubJournal],
    }).compileComponents();

    fixture = TestBed.createComponent(ClubJournal);

    component = fixture.componentInstance;

    fixture.componentRef.setInput(
      'articles',
      articles
    );
  });

  it('crée le composant', () => {

    fixture.detectChanges();

    expect(component).toBeTruthy();
  });

  it.each([true, false])('affiche le blason personnalisé du côté indiqué par le match (%s)', playerAtHome => {
    fixture.componentRef.setInput('customLogoId', 'tour');
    fixture.componentRef.setInput('articles', [{
      ...articles[0], playerAtHome,
      homeClubLogoId: playerAtHome ? null : 91,
      awayClubLogoId: playerAtHome ? 91 : null,
    }]);
    fixture.detectChanges();

    const logos = [...(fixture.nativeElement as HTMLElement).querySelectorAll('.journal-score img')]
      .map(img => img.getAttribute('src'));
    expect(logos[playerAtHome ? 0 : 1]).toContain('logo-03-tour.png');
    expect(logos[playerAtHome ? 1 : 0]).toBe('/api/club-logos/91.png?size=64');
  });

  it('affiche la première actualité de l’API à la une', () => {

    fixture.detectChanges();

    expect(component.mainArticle()?.id)
      .toBe('1');

    expect(
      fixture.nativeElement.querySelector(
        '.journal-headline'
      ).textContent.trim()
    ).toBe('Martin signe un doublé');

    expect(component.secondaryArticles())
      .toHaveLength(2);
  });

  it('conserve la priorité de l’API à date égale sans trier par identifiant', () => {
    const [match, record, trophy] = articles;
    fixture.componentRef.setInput('articles', [trophy, record, match]
      .map(article => ({ ...article, date: match.date })));

    fixture.detectChanges();

    expect(component.mainArticle()?.id).toBe(trophy.id);
    expect(component.secondaryArticles().map(article => article.id)).toEqual([record.id, match.id]);
  });

  it.each([1, 2])('affiche un journal de %i article(s) sans case secondaire vide', count => {
    fixture.componentRef.setInput('articles', articles.slice(0, count));
    fixture.detectChanges();

    expect(component.mainArticle()?.id).toBe('1');
    expect(fixture.nativeElement.querySelectorAll('.journal-news')).toHaveLength(count - 1);
    expect(fixture.nativeElement.querySelector('.journal-action').textContent.trim()).toBe('Archives du journal');
  });

  it('affiche le score associé à une actualité', () => {

    fixture.detectChanges();

    const score =
      fixture.nativeElement.querySelector(
        '.journal-score'
      ) as HTMLElement;

    expect(score.textContent)
      .toContain('FC Doudou');

    expect(score.textContent)
      .toContain('3 – 1');

    expect(score.textContent)
      .toContain('Union Nord');
  });

  it('change l’actualité principale au clic', () => {

    fixture.detectChanges();

    const button =
      fixture.nativeElement.querySelector(
        '.journal-news'
      ) as HTMLButtonElement;

    button.click();

    fixture.detectChanges();

    expect(component.mainArticle()?.id)
      .toBe('2');

    expect(
      fixture.nativeElement.querySelector(
        '.journal-headline'
      ).textContent.trim()
    ).toBe('Nouveau record');

    expect(
      fixture.nativeElement.querySelector(
        '.journal-score'
      )
    ).toBeNull();

    expect(
      component.secondaryArticles()
        .some(article => article.id === '1')
    ).toBe(true);
  });

  it('gère un journal sans aucune actualité', () => {

    fixture.componentRef.setInput(
      'articles',
      []
    );

    fixture.detectChanges();

    expect(component.mainArticle())
      .toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '.journal-empty'
      )
    ).not.toBeNull();

    expect(
      fixture.nativeElement.querySelector(
        '.journal-headline'
      )
    ).toBeNull();
  });

  it('limite le journal aux trois actualités les plus récentes', () => {

    fixture.componentRef.setInput('articles', [
      ...articles,
      {
        id: '4',
        date: '2030-07-01',
        category: 'FUN',
        title: 'Une soirée burgers pour le vestiaire',
        description: 'Un moment convivial entre joueurs.',
      },
    ]);

    fixture.detectChanges();

    expect(
      component.latestArticles().map(
        article => article.id
      )
    ).toEqual(['1', '2', '3']);
  });
  it('signale la satire à la une et dans la liste sans toucher au texte de l’article', () => {
    const satire = {
      ...articles[1], category: 'FUN', title: 'FC Valmont — Un sujet de vestiaire',
      description: 'Le groupe familial a demandé des explications.',
    };
    fixture.componentRef.setInput('articles', [articles[0], satire]);
    fixture.detectChanges();

    const secondary = fixture.nativeElement.querySelector('.journal-news');
    expect(secondary.querySelector('.journal-satire').textContent).toContain('Satire');
    secondary.click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('.journal-date .journal-satire').textContent).toBe('Satire');
    expect(fixture.nativeElement.querySelector('.journal-description').textContent.trim()).toBe(satire.description);
  });
});
