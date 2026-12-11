import { Component, inject, input } from '@angular/core';
import { TraductionService } from '@vinasign/commun';

/** Progression de la révocation (maquette 03) : liste ordonnée, étape courante annoncée, étapes faites dites en texte. */
@Component({
  selector: 'app-etapes-revocation',
  template: `
    <ol class="etapes" [attr.aria-label]="i18n.t('revocation.progression')">
      @for (cle of etapes; track cle; let i = $index) {
        <li [class.courante]="i === courante()" [class.faite]="i < courante()" [attr.aria-current]="i === courante() ? 'step' : null">
          <span class="numero" aria-hidden="true">{{ i < courante() ? '✓' : i + 1 }}</span>
          <span>{{ i18n.t(cle) }}@if (i < courante()) {<span class="visuellement-masque"> — {{ i18n.t('revocation.faite') }}</span>}</span>
        </li>
      }
    </ol>
  `,
  styles: `
    .etapes { list-style: none; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); gap: var(--vs-espace-3);
      padding: 0; margin: var(--vs-espace-5) 0; }
    li { display: flex; align-items: flex-start; gap: var(--vs-espace-2); min-width: 0; }
    .numero { flex-shrink: 0; display: inline-grid; place-items: center; width: 2rem; height: 2rem; border-radius: 50%;
      border: 2px solid var(--vs-texte-doux); font-weight: 700; }
    .courante { font-weight: 700; }
    .courante .numero { background: var(--vs-primaire); border-color: var(--vs-primaire); color: var(--vs-sur-primaire); }
    .faite .numero { border-color: var(--vs-succes); color: var(--vs-succes); }
    li > span:last-child { padding-top: .25rem; }
  `,
})
export class EtapesRevocation {
  protected readonly i18n = inject(TraductionService);
  protected readonly etapes = ['revocation.etape.demande', 'revocation.etape.controle', 'revocation.etape.publiee'];
  readonly courante = input.required<number>();
}
