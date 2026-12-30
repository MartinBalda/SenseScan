const en = {
  title: 'SenseScan in React Native',
  scanWithCamera: 'Scan with the camera',
  readFromImage: 'Read from an image or file',
  settings: 'SenseScan settings',
  nothingYet: 'Nothing read yet.',
  readNotUsed: 'A code was read but not accepted.',
  nothingRead: 'Nothing was read.',
  failed: 'SenseScan could not open.',
  forDevelopers: 'Option for developers',
  returnAtOnce: 'Return the code without showing the result',
};

const es: typeof en = {
  title: 'SenseScan en React Native',
  scanWithCamera: 'Escanear con la cámara',
  readFromImage: 'Leer desde una imagen o un archivo',
  settings: 'Configuración de SenseScan',
  nothingYet: 'Todavía no se leyó nada.',
  readNotUsed: 'Se leyó un código, pero no se aceptó.',
  nothingRead: 'No se leyó nada.',
  failed: 'No se pudo abrir SenseScan.',
  forDevelopers: 'Opción para programadores',
  returnAtOnce: 'Devolver el código sin mostrar el resultado',
};

export function textsFor(locale: string) {
  return locale.toLowerCase().startsWith('es') ? es : en;
}

/** In the phone's language. */
export const texts = textsFor(Intl.DateTimeFormat().resolvedOptions().locale);
