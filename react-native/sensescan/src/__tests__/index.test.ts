import NativeSenseScan from '../NativeSenseScan';
import {openSettings, scanFromImage, scanWithCamera} from '../index';

jest.mock('../NativeSenseScan', () => ({
  __esModule: true,
  default: {
    scanWithCamera: jest.fn(),
    scanFromImage: jest.fn(),
    openSettings: jest.fn(),
  },
}));
const mockNative = jest.mocked(NativeSenseScan);


beforeEach(() => jest.resetAllMocks());

test('waits for the person to accept unless the app asks for the code at once', async () => {
  mockNative.scanWithCamera.mockResolvedValue({type: 'cancelled'});
  mockNative.scanFromImage.mockResolvedValue({type: 'cancelled'});

  await scanWithCamera();
  await scanFromImage();
  await scanWithCamera({returnAtOnce: true});
  await scanFromImage({returnAtOnce: true});

  expect(mockNative.scanWithCamera.mock.calls).toEqual([[false], [true]]);
  expect(mockNative.scanFromImage.mock.calls).toEqual([[false], [true]]);
});

test('a used code has its value, format, description and warnings', async () => {
  const used = {
    type: 'used',
    value: 'http://example.com',
    format: 'QR_CODE',
    description: 'Link to example.com',
    warnings: [{kind: 'notHttps', message: 'Not a secure connection.'}],
  };
  mockNative.scanWithCamera.mockResolvedValue(used);

  expect(await scanWithCamera()).toEqual(used);
});

test('a used code always has a list of warnings', async () => {
  mockNative.scanFromImage.mockResolvedValue({
    type: 'used',
    value: '1',
    format: 'QR_CODE',
  });

  expect(await scanFromImage()).toMatchObject({value: '1', warnings: []});
});

test('tells apart leaving, not accepting and an error', async () => {
  const error = {type: 'error', reason: 'noCamera', message: 'No camera.'};
  mockNative.scanWithCamera
    .mockResolvedValueOnce({type: 'readNotUsed'})
    .mockResolvedValueOnce({type: 'cancelled'})
    .mockResolvedValueOnce(error);

  expect(await scanWithCamera()).toEqual({type: 'readNotUsed'});
  expect(await scanWithCamera()).toEqual({type: 'cancelled'});
  expect(await scanWithCamera()).toEqual(error);
});

test('a failure to open reaches the app', async () => {
  mockNative.scanWithCamera.mockRejectedValue(new Error('noScreen'));
  mockNative.openSettings.mockRejectedValue(new Error('noScreen'));

  await expect(scanWithCamera()).rejects.toThrow('noScreen');
  await expect(openSettings()).rejects.toThrow('noScreen');
});

test('an answer it does not know is a failure, not the person leaving', async () => {
  mockNative.scanWithCamera.mockResolvedValue({type: 'somethingNew'});

  await expect(scanWithCamera()).rejects.toThrow('somethingNew');
});
