import React from 'react';
import renderer, {act} from 'react-test-renderer';
import {AccessibilityInfo, AppState, Platform, StyleSheet} from 'react-native';
import App, {answerFor} from '../App';
import {texts, textsFor} from '../texts';

const mockScan = jest.fn();
const mockImage = jest.fn();
const mockSettings = jest.fn();
jest.mock('react-native-sensescan', () => ({
  scanWithCamera: (options: unknown) => mockScan(options),
  scanFromImage: (options: unknown) => mockImage(options),
  openSettings: () => mockSettings(),
}));
jest.mock('react-native-safe-area-context', () => ({
  SafeAreaProvider: ({children}: {children: React.ReactNode}) => children,
  useSafeAreaInsets: () => ({top: 0, bottom: 0, left: 0, right: 0}),
}));

let tree: renderer.ReactTestRenderer | undefined;

// Its timers end with it.
afterEach(() => act(async () => tree?.unmount()));

async function open() {
  await act(async () => {
    tree = renderer.create(<App />, {createNodeMock: element => element});
  });
  const root = tree!.root;
  const find = (role: string, label: string) =>
    root.find(
      it =>
        it.props.accessibilityRole === role &&
        typeof it.props.onPress === 'function' &&
        (it.props.accessibilityLabel === label ||
          it.findAll(child => child.props.children === label).length > 0),
    );
  const press = (role: string, label: string) =>
    act(async () => {
      find(role, label).props.onPress();
    });
  const answer = () =>
    root.find(it => it.props.accessibilityLiveRegion === 'polite').props
      .children;
  const text = (label: string) =>
    root.findAll(it => it.props.children === label && it.props.style)[0]
      .props.style;
  return {find, press, answer, text};
}

/** What Android tells the app: SenseScan covers it, or it is back in front. */
let tell: (event: 'focus' | 'blur') => Promise<void>;

beforeEach(() => {
  jest.resetAllMocks();
  const listeners: Array<[string, () => void]> = [];
  jest
    .spyOn(AppState, 'addEventListener')
    .mockImplementation((event, listener) => {
      listeners.push([event, listener as () => void]);
      return {remove: () => {}} as ReturnType<typeof AppState.addEventListener>;
    });
  tell = event =>
    act(async () =>
      listeners.filter(([name]) => name === event).forEach(([, it]) => it()),
    );
});

test('shows the answer once it is back in front, for TalkBack to say it', async () => {
  let finish!: (outcome: object) => void;
  mockScan.mockReturnValue(new Promise(resolve => (finish = resolve)));
  const screen = await open();
  await screen.press('button', texts.scanWithCamera);
  await tell('blur');

  await act(async () => finish({type: 'readNotUsed'}));
  expect(screen.answer()).toBe('');

  await tell('focus');
  expect(screen.answer()).toBe(texts.readNotUsed);
});

test('takes VoiceOver to the answer, once the closed screen has let go', async () => {
  jest.useFakeTimers();
  const platform = jest.replaceProperty(Platform, 'OS', 'ios');
  const focused = jest
    .spyOn(AccessibilityInfo, 'sendAccessibilityEvent')
    .mockImplementation(() => {});
  try {
    mockScan.mockResolvedValue({type: 'cancelled'});
    const screen = await open();
    await screen.press('button', texts.scanWithCamera);
    expect(screen.answer()).toBe(texts.nothingRead);
    expect(focused).not.toHaveBeenCalled();

    await act(async () => jest.advanceTimersByTime(500));

    expect(focused).toHaveBeenCalledTimes(1);
    // The view stands for itself here, so its text tells which one it is.
    const [view, event] = focused.mock.calls[0] as unknown as [
      React.ReactElement<{children: string}>,
      string,
    ];
    expect(view.props.children).toBe(texts.nothingRead);
    expect(event).toBe('focus');

    // A new read before VoiceOver moves: the answer is empty and SenseScan is opening.
    await screen.press('button', texts.scanWithCamera);
    mockScan.mockReturnValue(new Promise(() => {}));
    await screen.press('button', texts.scanWithCamera);
    await act(async () => jest.advanceTimersByTime(500));
    expect(focused).toHaveBeenCalledTimes(1);

    // Two answers with no new read between them: it goes to each one.
    mockScan.mockResolvedValue({type: 'cancelled'});
    await screen.press('button', texts.scanWithCamera);
    await act(async () => jest.advanceTimersByTime(500));
    expect(focused).toHaveBeenCalledTimes(2);
    mockSettings.mockRejectedValue(new Error('noScreen'));
    await screen.press('button', texts.settings);
    await act(async () => jest.advanceTimersByTime(500));
    expect(focused).toHaveBeenCalledTimes(3);
  } finally {
    platform.restore();
    jest.useRealTimers();
  }
});

test("the text is as large as SenseScan's", async () => {
  const screen = await open();
  const size = (text: string) => StyleSheet.flatten(screen.text(text)).fontSize;

  expect(
    [texts.scanWithCamera, texts.readFromImage, texts.settings].map(size),
  ).toEqual([16, 16, 16]);
  expect(
    [texts.nothingYet, texts.forDevelopers, texts.returnAtOnce].map(size),
  ).toEqual([18, 18, 18]);
});

test('says the code that came back from the camera', async () => {
  mockScan.mockResolvedValue({
    type: 'used',
    value: '123',
    format: 'EAN_13',
    description: 'Product 123',
    warnings: [{kind: 'expiredProduct', message: 'It has expired.'}],
  });
  const screen = await open();
  expect(screen.answer()).toBe(texts.nothingYet);

  await screen.press('button', texts.scanWithCamera);

  expect(mockScan).toHaveBeenCalledWith({returnAtOnce: false});
  expect(screen.answer()).toBe('Product 123\nIt has expired.');
});

test('the switch asks for the code at once, and says whether it is on', async () => {
  mockImage.mockResolvedValue({
    type: 'used',
    value: '123',
    format: 'EAN_13',
    description: 'Product 123',
    warnings: [],
  });
  const screen = await open();
  const checked = () =>
    screen.find('switch', texts.returnAtOnce).props.accessibilityState.checked;
  expect(checked()).toBe(false);

  await screen.press('switch', texts.returnAtOnce);
  expect(checked()).toBe(true);
  await screen.press('button', texts.readFromImage);

  expect(mockImage).toHaveBeenCalledWith({returnAtOnce: true});
  expect(screen.answer()).toBe('123');
});

test('a second tap while SenseScan opens leaves the answer to the first', async () => {
  let finish!: (outcome: object) => void;
  mockScan.mockReturnValueOnce(new Promise(resolve => (finish = resolve)));
  mockScan.mockRejectedValueOnce(
    Object.assign(new Error('Already open.'), {code: 'alreadyOpen'}),
  );
  const screen = await open();
  await screen.press('button', texts.scanWithCamera);
  await screen.press('button', texts.scanWithCamera);
  expect(screen.answer()).toBe('');

  await act(async () => finish({type: 'cancelled'}));
  expect(screen.answer()).toBe(texts.nothingRead);
});

test('says when SenseScan could not open', async () => {
  mockScan.mockRejectedValue(new Error('noScreen'));
  const screen = await open();

  await screen.press('button', texts.scanWithCamera);

  expect(screen.answer()).toBe(texts.failed);
});

test("says when SenseScan's settings could not open", async () => {
  mockSettings.mockRejectedValue(new Error('noScreen'));
  const screen = await open();

  await screen.press('button', texts.settings);

  expect(screen.answer()).toBe(texts.failed);
});

test('says the code itself when it has no description', () => {
  expect(
    answerFor({type: 'used', value: '123', format: 'EAN_13', warnings: []}, false),
  ).toBe('123');
});

test('tells apart leaving, not accepting and an error', () => {
  expect(answerFor({type: 'cancelled'}, false)).toBe(texts.nothingRead);
  expect(answerFor({type: 'readNotUsed'}, false)).toBe(texts.readNotUsed);
  expect(
    answerFor({type: 'error', reason: 'noCamera', message: 'No camera.'}, false),
  ).toBe('No camera.');
});

test('speaks Spanish on a phone in Spanish, and English on any other', () => {
  expect(textsFor('es-AR').scanWithCamera).toBe('Escanear con la cámara');
  expect(textsFor('de-DE').scanWithCamera).toBe('Scan with the camera');
});
