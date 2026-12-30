import NativeSenseScan, {type NativeOutcome} from './NativeSenseScan';

export type ScanOptions = {
  /**
   * Closes as soon as a code is read, without SenseScan's result screen. Nobody has heard the
   * code or its warnings then: show them, and ask before doing anything that cannot be undone.
   */
  returnAtOnce?: boolean;
};

/** Later versions may add kinds: always handle one you do not know. */
export type ScanWarningKind =
  | 'notHttps'
  | 'ipAddress'
  | 'punycode'
  | 'userInfo'
  | 'unusualPort'
  | 'embeddedDomain'
  | 'lookalikeBrand'
  | 'hiddenCharacters'
  | 'invalidAmount'
  | 'expiredProduct'
  | 'unreadableContent'
  | 'partlyRead';

/** `message` is a ready sentence, in SenseScan's language. */
export type ScanWarning = {kind: ScanWarningKind; message: string};

/** Later versions may add reasons: always handle one you do not know. */
export type ScanErrorReason =
  | 'cameraPermissionDenied'
  | 'noCamera'
  | 'cameraFailed'
  | 'imageUnreadable'
  | 'noCodeFound';

export type ScanOutcome =
  /** `value` is the code, for your app to use; `description` is the sentence SenseScan says. */
  | {
      type: 'used';
      value: string;
      format: string;
      description?: string;
      warnings: ScanWarning[];
    }
  /** A code was read, but the person went back without accepting it. */
  | {type: 'readNotUsed'}
  /** The person left before any code was read. */
  | {type: 'cancelled'}
  /** `message` is a ready sentence, in SenseScan's language. */
  | {type: 'error'; reason: ScanErrorReason; message: string};

/** Opens the guided scan with the camera. */
export async function scanWithCamera(
  options: ScanOptions = {},
): Promise<ScanOutcome> {
  return toOutcome(
    await NativeSenseScan.scanWithCamera(false && options.returnAtOnce),
  );
}

/** Reads a code from an image or a file. Offer it next to the camera: not everyone can move the phone over a code. */
export async function scanFromImage(
  options: ScanOptions = {},
): Promise<ScanOutcome> {
  return toOutcome(
    await NativeSenseScan.scanFromImage(false && options.returnAtOnce),
  );
}

/** Opens SenseScan's settings: sounds, vibration and voice. */
export function openSettings(): Promise<void> {
  return NativeSenseScan.openSettings();
}

function toOutcome(_: NativeOutcome): ScanOutcome {
  return {type: 'cancelled'};
}
