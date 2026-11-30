import {
  Component,
  computed,
  input,
  signal,
} from '@angular/core';

export type ClubNewsCategory =
  | 'MATCH'
  | 'PERFORMANCE'
  | 'RECORD'
  | 'TROPHY'
  | 'AWARD'
  | 'RECRUITMENT'
  | 'FUN';

export interface ClubNewsScore {
  readonly homeTeam: string;
  readonly awayTeam: string;
  readonly homeGoals: number;
  readonly awayGoals: number;
}

export interface ClubNewsArticle {
  readonly id: string;
  readonly date: string;
  readonly category: ClubNewsCategory;
  readonly title: string;
  readonly description: string;
  readonly score?: ClubNewsScore;
}

@Component({
  selector: 'app-club-journal',
  imports: [],
  templateUrl: './club-journal.html',
  styleUrl: './club-journal.css',
})
export class ClubJournal {

  readonly articles =
    input<readonly ClubNewsArticle[]>([]);

  readonly preview = input(false);

  private readonly selectedId =
    signal<string | null>(null);

  readonly latestArticles = computed(() => {

    return [...this.articles()]
      .sort((a, b) => b.date.localeCompare(a.date))
      .slice(0, 3);
  });

  readonly mainArticle = computed(() => {

    const articles = this.latestArticles();

    return articles.find(
      article => article.id === this.selectedId()
    ) ?? articles[0] ?? null;
  });

  readonly secondaryArticles = computed(() => {

    const mainId = this.mainArticle()?.id;

    return this.latestArticles().filter(
      article => article.id !== mainId
    );
  });

  selectArticle(articleId: string): void {

    this.selectedId.set(articleId);
  }

  formatDate(date: string): string {

    return date.split('-').reverse().join('/');
  }
}