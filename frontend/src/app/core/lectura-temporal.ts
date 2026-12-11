export class LecturaTemporal<T> {
  private entrada?: { valor: Promise<T>; vence: number };
  obtener(cargar: () => Promise<T>): Promise<T> {
    if (this.entrada && this.entrada.vence > Date.now()) return this.entrada.valor;
    const valor = cargar().catch((error: unknown) => {
      if (this.entrada?.valor === valor) this.invalidar();
      throw error;
    });
    this.entrada = { valor, vence: Date.now() + 30_000 };
    return valor;
  }
  invalidar() { this.entrada = undefined; }
}
