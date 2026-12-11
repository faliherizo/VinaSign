import { expect, type BrowserContext, type Locator, type Page } from '@playwright/test'

/**
 * Prise de vue de la démonstration : gestes à cadence humaine et curseur visible, pour une vidéo tournée en temps réel
 * (jamais accélérée au montage). Playwright ne filme pas le pointeur : un curseur est dessiné dans chaque document et
 * suit les vrais événements de la souris. Narration, cartons de chapitre et panneaux d'appels d'API sont posés dans la
 * page filmée elle-même, sans quitter l'écran en cours (les jetons du portail ne vivent qu'en mémoire, VS-ADR-009).
 */

/** Cadence des gestes (ms) : saisie caractère par caractère, temps de lecture après l'arrivée sur un écran. */
export const CADENCE = { frappe: 95, lecture: 1800, lectureDense: 3500, deplacement: 22, avantClic: 250 }

/** Répétition sans tournage (DEMO_REPETITION=1) : mêmes gestes et vérifications, sans les temps de narration ni de lecture. */
const REPETITION = process.env.DEMO_REPETITION === '1'

export type Moment = { t: number; voix: string; texte: string; chapitre?: string }
export type Chapitre = { cle: string; titre: string; sous: string; voix: string }
export type AppelJournal = { appel: string; statut: number; note?: string }

/** Curseur et halo de clic, dessinés dans chaque document (iframes comprises : le cadre dessine le sien). */
const CURSEUR = `(() => {
  const ID = 'vs-demo-curseur';
  const dessiner = () => {
    let c = document.getElementById(ID);
    if (c) return c;
    c = document.createElement('div');
    c.id = ID; c.setAttribute('aria-hidden', 'true');
    c.style.cssText = 'position:fixed;left:0;top:0;width:24px;height:24px;z-index:2147483647;pointer-events:none;transform:translate(-200px,-200px)';
    c.innerHTML = '<svg width="24" height="24" viewBox="0 0 24 24"><path d="M3 2 L3 19.5 L7.6 15.2 L10.8 22 L14 20.6 L10.9 13.9 L17.2 13.9 Z" fill="#111" stroke="#fff" stroke-width="1.6" stroke-linejoin="round"/></svg>';
    (document.body || document.documentElement).appendChild(c);
    return c;
  };
  addEventListener('mousemove', (e) => {
    const c = dessiner();
    c.style.display = e.target instanceof HTMLIFrameElement ? 'none' : 'block';
    c.style.transform = 'translate(' + (e.clientX - 3) + 'px,' + (e.clientY - 2) + 'px)';
  }, true);
  addEventListener('mousedown', (e) => {
    const h = document.createElement('div'); h.setAttribute('aria-hidden', 'true');
    h.style.cssText = 'position:fixed;z-index:2147483646;pointer-events:none;width:36px;height:36px;border-radius:50%;' +
      'border:3px solid #e0a100;background:rgba(224,161,0,.25);left:' + (e.clientX - 18) + 'px;top:' + (e.clientY - 18) + 'px;' +
      'transition:transform .45s ease-out,opacity .45s ease-out';
    (document.body || document.documentElement).appendChild(h);
    requestAnimationFrame(() => { h.style.transform = 'scale(1.8)'; h.style.opacity = '0'; });
    setTimeout(() => h.remove(), 600);
  }, true);
})()`

export async function installerCurseur(contexte: BrowserContext): Promise<void> {
  await contexte.addInitScript(CURSEUR)
}

const echapper = (t: string) => t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')

export class Camera {
  readonly chronologie: Moment[] = []
  private x = 640
  private y = 360

  constructor(readonly page: Page, private readonly debut: number, private readonly durees: Record<string, number>,
    private readonly narration: Record<string, string>) {
    // Après chaque navigation, le curseur réapparaît où se trouve la souris.
    page.on('load', () => void page.mouse.move(this.x, this.y).catch(() => undefined))
  }

  /** Narration posée sur la chronologie, puis le temps de la dire avant le geste suivant. */
  async dire(cle: string): Promise<void> {
    const texte = this.narration[cle]
    expect(texte, `narration « ${cle} » absente de donnees/demonstration.json`).toBeTruthy()
    await this.direTexte(texte)
  }

  private async direTexte(texte: string, chapitre?: string): Promise<void> {
    this.chronologie.push({ t: Date.now() - this.debut, voix: texte, texte, chapitre })
    await this.page.waitForTimeout(REPETITION ? 100 : Math.round(((this.durees[texte] ?? 3.5) + 0.6) * 1000))
  }

  /** Temps de lecture d'un écran qui vient de s'afficher. */
  async lire(dense = false): Promise<void> {
    await this.page.waitForTimeout(REPETITION ? 100 : dense ? CADENCE.lectureDense : CADENCE.lecture)
  }

  async aller(url: string): Promise<void> {
    await this.page.goto(url)
    await this.lire()
  }

  /** Amène l'élément au milieu de l'écran par un défilement doux. */
  async montrer(cible: Locator): Promise<void> {
    await cible.first().waitFor({ state: 'visible' })
    await cible.first().evaluate((e) => e.scrollIntoView({ behavior: 'smooth', block: 'center' }))
    await this.page.waitForTimeout(900)
  }

  async defiler(dy: number): Promise<void> {
    await this.page.evaluate((d) => window.scrollBy({ top: d, behavior: 'smooth' }), dy)
    await this.page.waitForTimeout(1200)
  }

  /** Déplace la souris à vitesse de main jusqu'au point visé. */
  async glisser(x: number, y: number): Promise<void> {
    const distance = Math.hypot(x - this.x, y - this.y)
    await this.page.mouse.move(x, y, { steps: Math.max(8, Math.min(40, Math.round(distance / CADENCE.deplacement))) })
    this.x = x
    this.y = y
  }

  async viser(cible: Locator): Promise<void> {
    const c = cible.first()
    await c.waitFor({ state: 'visible' })
    await c.evaluate((e) => e.scrollIntoView({ behavior: 'smooth', block: 'nearest' }))
    await this.page.waitForTimeout(400)
    const b = await c.boundingBox()
    if (b) await this.glisser(b.x + b.width / 2, b.y + b.height / 2)
    await this.page.waitForTimeout(CADENCE.avantClic)
  }

  async cliquer(cible: Locator): Promise<void> {
    await this.viser(cible)
    await cible.first().click()
  }

  async cocher(cible: Locator): Promise<void> {
    await this.viser(cible)
    await cible.first().check()
  }

  /** Saisie au clavier, caractère par caractère. */
  async saisir(champ: Locator, texte: string): Promise<void> {
    await this.cliquer(champ)
    await champ.first().fill('')
    await champ.first().pressSequentially(texte, { delay: CADENCE.frappe })
  }

  async choisir(liste: Locator, libelle: string): Promise<void> {
    await this.viser(liste)
    await liste.first().selectOption({ label: libelle })
    await this.page.waitForTimeout(500)
  }

  /** Pose une calque plein écran dans la page en cours, le temps d'une narration, puis le retire. */
  private async calque(html: string, texte: string, chapitre?: string): Promise<void> {
    await this.page.evaluate((contenu) => {
      const d = document.createElement('div')
      d.id = 'vs-demo-calque'
      d.setAttribute('aria-hidden', 'true')
      d.style.cssText = 'position:fixed;inset:0;z-index:2147483645;opacity:0;transition:opacity .5s'
      d.innerHTML = contenu
      document.body.appendChild(d)
      requestAnimationFrame(() => { d.style.opacity = '1' })
    }, html)
    await this.direTexte(texte, chapitre)
    await this.page.evaluate(() => {
      const d = document.getElementById('vs-demo-calque')
      if (d) { d.style.opacity = '0'; setTimeout(() => d.remove(), 500) }
    })
    await this.page.waitForTimeout(600)
  }

  /** Carton de chapitre, narré. */
  async carton(c: Chapitre, numero: number, total: number): Promise<void> {
    await this.calque(`<div style="width:100%;height:100%;display:flex;flex-direction:column;justify-content:center;align-items:center;
      background:linear-gradient(135deg,#0b3d6b,#145da0);color:#fff;font-family:Arial,Helvetica,sans-serif;text-align:center">
      <div style="font-size:20px;letter-spacing:.25em;color:#bcd6ee;margin-bottom:22px">CHAPITRE ${numero} / ${total}</div>
      <div style="font-size:44px;font-weight:bold;max-width:1080px;line-height:1.25;margin-bottom:18px">${echapper(c.titre)}</div>
      <div style="font-size:24px;color:#dbe8f5;max-width:1000px">${echapper(c.sous)}</div></div>`, c.voix, c.titre)
  }

  /** Courriel réellement reçu (sujet et texte), posé en calque sur l'écran en cours. */
  async courriel(sujet: string, texte: string, voix: string): Promise<void> {
    await this.calque(`<div style="width:100%;height:100%;display:flex;justify-content:center;align-items:center;background:rgba(5,20,35,.6)">
      <article style="width:760px;background:#fff;color:#1d2733;border-radius:10px;font-family:Arial,Helvetica,sans-serif;
      box-shadow:0 10px 40px rgba(0,0,0,.45);overflow:hidden">
      <div style="background:#e9eef3;padding:16px 24px;font-size:20px;font-weight:bold">✉ ${echapper(sujet)}</div>
      <pre style="margin:0;padding:20px 24px;font:17px/1.5 Arial,Helvetica,sans-serif;white-space:pre-wrap">${echapper(texte.trim())}</pre>
      </article></div>`, this.narration[voix])
  }

  /** Panneau des appels d'API réellement faits (méthode, chemin, statut), le temps de la narration. */
  async panneau(titre: string, appels: AppelJournal[], voix: string): Promise<void> {
    const lignes = appels.map((a) => {
      const couleur = a.statut < 300 ? '#7ee2a8' : a.statut < 500 ? '#ffd479' : '#ff8a8a'
      return `<li style="margin:0 0 12px;list-style:none"><span style="color:#e6edf3;background:none;padding:0;font:inherit">${echapper(a.appel)}</span>
        <strong style="color:${couleur};margin-left:10px">${a.statut}</strong>
        ${a.note ? `<div style="color:#9fb3c8;font-size:15px;margin-top:2px">${echapper(a.note)}</div>` : ''}</li>`
    }).join('')
    await this.calque(`<div style="width:100%;height:100%;display:flex;justify-content:center;align-items:center;background:rgba(5,20,35,.72)">
      <section style="width:1080px;max-height:640px;overflow:hidden;background:#0d1b2a;border-radius:12px;padding:26px 32px;
      font-family:Menlo,Consolas,monospace;font-size:17px;box-shadow:0 10px 40px rgba(0,0,0,.5)">
      <div style="font-family:Arial,Helvetica,sans-serif;color:#bcd6ee;font-size:22px;font-weight:bold;margin-bottom:18px">${echapper(titre)}</div>
      <ul style="margin:0;padding:0">${lignes}</ul></section></div>`, this.narration[voix])
  }
}
