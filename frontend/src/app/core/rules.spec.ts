import { addMinutes } from '../pages/panel';
import { toAnswers } from '../shared/exam-import';
import { parseTable } from './format';

describe('parseTable', () => {
  it('separa un bloque pegado desde Excel y descarta las líneas vacías del final', () => {
    expect(parseTable('70000001\tA\tC\r\n70000002\t\tB\r\n\r\n')).toEqual([['70000001', 'A', 'C'], ['70000002', '', 'B']]);
  });
  it('acepta CSV con punto y coma o con coma', () => {
    expect(parseTable('1;A;B')).toEqual([['1', 'A', 'B']]);
    expect(parseTable('1,A,B')).toEqual([['1', 'A', 'B']]);
  });
});

describe('toAnswers', () => {
  it('marca los blancos con guion', () => expect(toAnswers(['A', '', 'C'])).toBe('A-C'));
  it('una fila totalmente en blanco equivale a no tener hoja', () => expect(toAnswers(['', '', ''])).toBeNull());
});

describe('addMinutes', () => {
  it('calcula el límite de puntualidad', () => expect(addMinutes('07:55', 10)).toBe('08:05'));
  it('no pasa de las 23:59', () => expect(addMinutes('23:55', 20)).toBe('23:59'));
});
