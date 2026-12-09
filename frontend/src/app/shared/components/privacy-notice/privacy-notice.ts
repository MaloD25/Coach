import { Component } from '@angular/core';

@Component({
  selector: 'app-privacy-notice',
  styles: `
    :host(.profile-copy) h2 { margin: 0 0 .45rem; font: 700 1.45rem/1.2 Georgia, 'Times New Roman', serif; }
    :host(.profile-copy) h3 { margin: 1rem 0 .3rem; padding-top: .75rem; border-top: 1px solid #d8ded3; font-size: 1rem; }
    :host(.profile-copy) p, :host(.profile-copy) ul { margin: .35rem 0; color: #355347; font-size: .92rem; }
    :host(.profile-copy) ul { padding-inline-start: 1.2rem; }
    :host(.profile-copy) li { margin-block: .2rem; }
  `,
  template: `
    <h2>Politique de confidentialité provisoire</h2>
    <p>Cette première version décrit le fonctionnement actuel de Coach. Elle reste à compléter et à valider avant publication.</p>
    <h3>Données et usages</h3>
    <p>Coach utilise le pseudo, l’adresse e-mail, la date d’inscription et une empreinte du mot de passe pour gérer le compte.
      Le service conserve aussi les préférences et les données de jeu, dont le club, l’effectif, les packs, les matchs et les résultats de carrière.</p>
    <p>Des cookies servent à maintenir la session et à protéger les actions contre les requêtes forgées.</p>
    <h3>Gestion du compte</h3>
    <p>Le profil permet de consulter les informations du compte, de modifier le pseudo ou le mot de passe et de demander
      la suppression définitive du compte et de la carrière. Le catalogue sportif partagé est conservé.</p>
    <h3>Informations à compléter avant publication</h3>
    <ul>
      <li>Identité du responsable du traitement et coordonnées de contact.</li>
      <li>Prestations et localisation de l’hébergement.</li>
      <li>Durées de conservation, notamment pour les sauvegardes et journaux éventuels.</li>
      <li>Prestataires éventuels et traitements qui leur sont confiés.</li>
    </ul>
  `,
})
export class PrivacyNotice {}
