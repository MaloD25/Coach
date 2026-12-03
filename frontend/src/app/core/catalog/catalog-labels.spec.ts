import { clubLabel, leagueLabel, nationalityLabel } from './catalog-labels';

describe('Appellations françaises du catalogue', () => {
  it('traduit les nationalités issues du catalogue', () => {
    expect([
      'England', 'Germany', 'Spain', 'Netherlands', 'Morocco', 'Brazil',
      'Congo DR', 'Korea Republic', 'Northern Ireland', 'TÜRKIYE',
    ].map(nationalityLabel)).toEqual([
      'Angleterre', 'Allemagne', 'Espagne', 'Pays-Bas', 'Maroc', 'Brésil',
      'République démocratique du Congo', 'Corée du Sud', 'Irlande du Nord', 'Turquie',
    ]);
  });

  it('utilise les appellations usuelles des clubs et des championnats', () => {
    expect(['Bayern München', 'Napoli', 'Paris Saint Germain', 'Manchester City'].map(clubLabel))
      .toEqual(['Bayern Munich', 'Naples', 'Paris Saint-Germain', 'Manchester City']);
    expect(['La Liga', 'Serie A', 'Premier League', 'Bundesliga', 'Ligue 1'].map(leagueLabel))
      .toEqual(['Liga', 'Serie A', 'Premier League', 'Bundesliga', 'Ligue 1']);
  });

  it('préserve les noms propres disponibles et distingue les informations absentes', () => {
    expect(nationalityLabel("Côte d'Ivoire")).toBe("Côte d'Ivoire");
    expect(nationalityLabel(' Inconnue ')).toBeNull();
    expect(nationalityLabel(null)).toBeNull();
    expect(clubLabel('  ')).toBeNull();
    expect(leagueLabel(undefined)).toBeNull();
  });
});
