export type Rol = 'ADMIN' | 'CAJERO' | 'MESERO_VENDEDOR' | 'COCINA';
const caja: Rol[] = ['ADMIN', 'CAJERO'];
const salon: Rol[] = [...caja, 'MESERO_VENDEDOR'];
const permisos: Record<string, readonly Rol[]> = {
  dashboard: ['ADMIN'],
  configuracion: ['ADMIN'],
  reportes: ['ADMIN'],
  categorias: ['ADMIN'],
  productos: ['ADMIN'],
  combos: ['ADMIN'],
  modificadores: ['ADMIN'],
  caja,
  ventas: caja,
  clientes: caja,
  pos: salon,
  mesas: salon,
  entregas: salon,
  comandas: ['ADMIN', 'CAJERO', 'COCINA'],
};

export function permite(rol: Rol | undefined, ruta: string): boolean {
  return !!rol && (permisos[ruta]?.includes(rol) ?? false);
}
export function inicio(rol: Rol): string {
  switch (rol) {
    case 'ADMIN':
      return '/dashboard';
    case 'CAJERO':
      return '/caja';
    case 'MESERO_VENDEDOR':
      return '/pos';
    case 'COCINA':
      return '/comandas';
  }
}
