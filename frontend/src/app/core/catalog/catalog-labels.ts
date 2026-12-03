// Catalogue labels are localized at display time. Source strings remain intact.
const frenchNationalities: Readonly<Record<string, string>> = {
  albania: 'Albanie',
  algeria: 'Algérie',
  argentina: 'Argentine',
  armenia: 'Arménie',
  australia: 'Australie',
  austria: 'Autriche',
  belgium: 'Belgique',
  benin: 'Bénin',
  bolivia: 'Bolivie',
  'bosnia and herzegovina': 'Bosnie-Herzégovine',
  brazil: 'Brésil',
  bulgaria: 'Bulgarie',
  cameroon: 'Cameroun',
  'cape verde': 'Cap-Vert',
  'central african republic': 'République centrafricaine',
  chile: 'Chili',
  'china pr': 'Chine',
  colombia: 'Colombie',
  comoros: 'Comores',
  'congo dr': 'République démocratique du Congo',
  croatia: 'Croatie',
  czechia: 'Tchéquie',
  denmark: 'Danemark',
  'dominican republic': 'République dominicaine',
  ecuador: 'Équateur',
  egypt: 'Égypte',
  england: 'Angleterre',
  'equatorial guinea': 'Guinée équatoriale',
  estonia: 'Estonie',
  finland: 'Finlande',
  gambia: 'Gambie',
  georgia: 'Géorgie',
  germany: 'Allemagne',
  greece: 'Grèce',
  guinea: 'Guinée',
  'guinea-bissau': 'Guinée-Bissau',
  haiti: 'Haïti',
  hungary: 'Hongrie',
  iceland: 'Islande',
  israel: 'Israël',
  italy: 'Italie',
  jamaica: 'Jamaïque',
  japan: 'Japon',
  jordan: 'Jordanie',
  'korea republic': 'Corée du Sud',
  lithuania: 'Lituanie',
  mexico: 'Mexique',
  montenegro: 'Monténégro',
  morocco: 'Maroc',
  netherlands: 'Pays-Bas',
  'new zealand': 'Nouvelle-Zélande',
  'north macedonia': 'Macédoine du Nord',
  'northern ireland': 'Irlande du Nord',
  norway: 'Norvège',
  poland: 'Pologne',
  'republic of ireland': 'Irlande',
  romania: 'Roumanie',
  russia: 'Russie',
  'saudi arabia': 'Arabie saoudite',
  scotland: 'Écosse',
  senegal: 'Sénégal',
  serbia: 'Serbie',
  slovakia: 'Slovaquie',
  slovenia: 'Slovénie',
  spain: 'Espagne',
  sweden: 'Suède',
  switzerland: 'Suisse',
  tanzania: 'Tanzanie',
  thailand: 'Thaïlande',
  tunisia: 'Tunisie',
  turkey: 'Turquie',
  türkiye: 'Turquie',
  usa: 'États-Unis',
  uzbekistan: 'Ouzbékistan',
  wales: 'Pays de Galles',
  zambia: 'Zambie',
};

const frenchClubs: Readonly<Record<string, string>> = {
  '1. fc köln': 'FC Cologne',
  alaves: 'Alavés',
  'as roma': 'AS Rome',
  'atletico madrid': 'Atlético Madrid',
  barcelona: 'FC Barcelone',
  'bayern münchen': 'Bayern Munich',
  bologna: 'Bologne',
  'deportivo la coruna': 'Deportivo La Corogne',
  'eintracht frankfurt': 'Eintracht Francfort',
  inter: 'Inter Milan',
  malaga: 'Málaga',
  napoli: 'Naples',
  'paris saint germain': 'Paris Saint-Germain',
  'racing santander': 'Racing de Santander',
  sevilla: 'FC Séville',
  valencia: 'Valence CF',
  'werder bremen': 'Werder Brême',
};

const frenchLeagues: Readonly<Record<string, string>> = {
  'la liga': 'Liga',
  laliga: 'Liga',
};

function label(value: string | null | undefined, names: Readonly<Record<string, string>>): string | null {
  const text = value?.trim().normalize('NFC');
  if (!text) return null;

  const key = text.toLowerCase();
  return Object.hasOwn(names, key) ? names[key] : text;
}

export function nationalityLabel(value: string | null | undefined): string | null {
  const name = label(value, frenchNationalities);
  return name?.toLowerCase() === 'inconnue' ? null : name;
}

export function clubLabel(value: string | null | undefined): string | null {
  return label(value, frenchClubs);
}

export function leagueLabel(value: string | null | undefined): string | null {
  return label(value, frenchLeagues);
}
