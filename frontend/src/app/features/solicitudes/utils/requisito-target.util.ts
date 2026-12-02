export function requisitoTargetId(seccion: string, clave = ''): string {
  return clave ? `requisito-${seccion}-${encodeURIComponent(clave)}` : `requisito-${seccion}`;
}
