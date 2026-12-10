/** Contraste WCAG 2.2 calculé, comme le serveur (Marque.contraste) : l'écran annonce le verdict avant l'envoi. */
export const CONTRASTE_MIN = 4.5;

function luminance(hex: string): number {
  const k = [0.2126, 0.7152, 0.0722];
  return k.reduce((l, coef, i) => {
    const c = parseInt(hex.substring(1 + 2 * i, 3 + 2 * i), 16) / 255;
    return l + coef * (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4));
  }, 0);
}

/** Rapport de contraste entre deux couleurs #rrggbb, de 1 à 21. */
export function contraste(a: string, b: string): number {
  const la = luminance(a);
  const lb = luminance(b);
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
}
