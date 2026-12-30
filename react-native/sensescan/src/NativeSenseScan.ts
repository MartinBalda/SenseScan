import type {TurboModule} from 'react-native';
import {TurboModuleRegistry} from 'react-native';

/** What crosses from the native side. `index.ts` turns it into the public `ScanOutcome`. */
export type NativeWarning = {kind: string; message: string};

export type NativeOutcome = {
  type: string;
  value?: string;
  format?: string;
  description?: string;
  warnings?: Array<NativeWarning>;
  reason?: string;
  message?: string;
};

export interface Spec extends TurboModule {
  scanWithCamera(returnAtOnce: boolean): Promise<NativeOutcome>;
  scanFromImage(returnAtOnce: boolean): Promise<NativeOutcome>;
  openSettings(): Promise<void>;
}

export default TurboModuleRegistry.getEnforcing<Spec>('SenseScan');
