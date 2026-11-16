import { RutFormatPipe } from './rut-format.pipe';

describe('RutFormatPipe', () => {
  const pipe = new RutFormatPipe();

  it('agrega puntos al RUT sin formato', () => {
    expect(pipe.transform('20354384-0')).toBe('20.354.384-0');
    expect(pipe.transform('1234567-8')).toBe('1.234.567-8');
  });

  it('conserva el dígito K y no duplica puntos', () => {
    expect(pipe.transform('12345678-k')).toBe('12.345.678-K');
    expect(pipe.transform('20.354.384-0')).toBe('20.354.384-0');
  });

  it('no modifica valores incompletos o malformados', () => {
    expect(pipe.transform('11-1')).toBe('11-1');
    expect(pipe.transform(null)).toBe('');
  });
});
