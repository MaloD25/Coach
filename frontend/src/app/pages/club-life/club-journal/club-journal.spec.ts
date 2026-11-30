import {
  ComponentFixture,
  TestBed,
} from '@angular/core/testing';

import {
  ClubJournal,
  type ClubNewsArticle,
} from './club-journal';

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

  it('affiche l’actualité la plus récente à la une', () => {

    fixture.componentRef.setInput(
      'articles',
      [...articles].reverse()
    );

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
});