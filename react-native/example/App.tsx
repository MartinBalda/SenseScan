import React, {useEffect, useRef, useState} from 'react';
import {
  AccessibilityInfo,
  AppState,
  Platform,
  Pressable,
  ScrollView,
  StatusBar,
  StyleSheet,
  Switch,
  Text,
  useColorScheme,
  View,
} from 'react-native';
import {
  SafeAreaProvider,
  useSafeAreaInsets,
} from 'react-native-safe-area-context';
import {
  openSettings,
  scanFromImage,
  type ScanOutcome,
  scanWithCamera,
} from 'react-native-sensescan';
import {texts} from './texts';

/** The smallest React Native app that opens SenseScan and shows what came back. */
export default function App() {
  return (
    <SafeAreaProvider>
      <Home />
    </SafeAreaProvider>
  );
}

function Home() {
  const dark = useColorScheme() === 'dark';
  const colors = dark ? darkColors : lightColors;
  const insets = useSafeAreaInsets();
  const [returnAtOnce, setReturnAtOnce] = useState(false);
  const [answer, setAnswer] = useState(texts.nothingYet);
  // The next answer, from the moment it arrives until this screen is back in front.
  const [waiting, setWaiting] = useState<string | null>(null);
  const inFront = useInFront();
  const answerView = useRef<React.ComponentRef<typeof Text>>(null);
  // Answers shown since the last read started.
  const [shown, setShown] = useState(0);

  // TalkBack says the answer when it changes, but not while SenseScan's screen is still closing.
  useEffect(() => {
    if (inFront && waiting !== null) {
      setAnswer(waiting);
      setWaiting(null);
      setShown(count => count + 1);
    }
  }, [inFront, waiting]);

  // VoiceOver does not say a text because it changed: it goes to the answer, so the person hears
  // it, once the closed screen has let go.
  useEffect(() => {
    if (Platform.OS !== 'ios' || shown === 0) return;
    const timer = setTimeout(() => {
      if (answerView.current) {
        AccessibilityInfo.sendAccessibilityEvent(answerView.current, 'focus');
      }
    }, 500);
    return () => clearTimeout(timer);
  }, [shown]);

  async function show(read: () => Promise<ScanOutcome>) {
    // The last answer goes when a new read starts, so the same code read twice is said twice.
    setAnswer('');
    setShown(0);
    try {
      setWaiting(answerFor(await read(), returnAtOnce));
    } catch (error) {
      // A second tap while SenseScan opens: the first one brings the answer.
      if ((error as {code?: string}).code !== 'alreadyOpen') {
        setWaiting(texts.failed);
      }
    }
  }

  const text = {color: colors.text};
  return (
    <ScrollView
      style={{backgroundColor: colors.background}}
      contentContainerStyle={[
        styles.page,
        {paddingTop: insets.top + 16, paddingBottom: insets.bottom + 16},
      ]}>
      <StatusBar barStyle={dark ? 'light-content' : 'dark-content'} />
      <Text accessibilityRole="header" style={[styles.title, text]}>
        {texts.title}
      </Text>
      {/* The camera is the main action, so its button is the only filled one. */}
      <Button
        label={texts.scanWithCamera}
        colors={colors}
        main
        onPress={() => show(() => scanWithCamera({returnAtOnce}))}
      />
      {/* Always next to the camera: not everyone can move the phone over a code. */}
      <Button
        label={texts.readFromImage}
        colors={colors}
        onPress={() => show(() => scanFromImage({returnAtOnce}))}
      />
      <Button
        label={texts.settings}
        colors={colors}
        onPress={() => openSettings().catch(() => setWaiting(texts.failed))}
      />
      {/* TalkBack says the answer when it changes. */}
      <Text
        ref={answerView}
        accessibilityLiveRegion="polite"
        style={[styles.body, text]}>
        {answer}
      </Text>
      <Text accessibilityRole="header" style={[styles.heading, text]}>
        {texts.forDevelopers}
      </Text>
      {/* Your app chooses this in its code; the switch is only here to try both ways. The whole
          row is the switch: one stop for a screen reader, and a target as wide as the screen. */}
      <Pressable
        accessibilityRole="switch"
        accessibilityLabel={texts.returnAtOnce}
        accessibilityState={{checked: returnAtOnce}}
        onPress={() => setReturnAtOnce(!returnAtOnce)}
        style={styles.row}>
        <Text style={[styles.body, styles.rowLabel, text]}>
          {texts.returnAtOnce}
        </Text>
        <View
          accessibilityElementsHidden
          importantForAccessibility="no-hide-descendants"
          pointerEvents="none">
          <Switch
            value={returnAtOnce}
            thumbColor={returnAtOnce ? colors.main : colors.border}
            trackColor={{false: colors.track, true: colors.trackOn}}
          />
        </View>
      </Pressable>
    </ScrollView>
  );
}

/** Android tells when another screen covers this one. On iPhone the answer comes once SenseScan's is gone. */
function useInFront() {
  const [inFront, setInFront] = useState(true);
  useEffect(() => {
    const blur = AppState.addEventListener('blur', () => setInFront(false));
    const focus = AppState.addEventListener('focus', () => setInFront(true));
    return () => {
      blur.remove();
      focus.remove();
    };
  }, []);
  return inFront;
}

/** `value` is the code, what an app acts on; `description` is the sentence SenseScan says. */
export function answerFor(outcome: ScanOutcome, returnAtOnce: boolean): string {
  switch (outcome.type) {
    case 'used': {
      // Returning at once this shows the code, as an app that goes on by itself would use it.
      const read = returnAtOnce
        ? outcome.value
        : (outcome.description ?? outcome.value);
      return [read, ...outcome.warnings.map(it => it.message)].join('\n');
    }
    case 'readNotUsed':
      return texts.readNotUsed;
    case 'cancelled':
      return texts.nothingRead;
    case 'error':
      return outcome.message;
  }
}

function Button({
  label,
  colors,
  main = false,
  onPress,
}: {
  label: string;
  colors: Colors;
  main?: boolean;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={({pressed}) => [
        styles.button,
        main
          ? {backgroundColor: colors.main, borderColor: colors.main}
          : {borderColor: colors.border},
        pressed && styles.pressed,
      ]}>
      <Text
        style={[
          styles.buttonLabel,
          {color: main ? colors.onMain : colors.text},
        ]}>
        {label}
      </Text>
    </Pressable>
  );
}

type Colors = typeof lightColors;

const lightColors = {
  background: '#FFFFFF',
  text: '#1D1B20',
  main: '#65558F',
  onMain: '#FFFFFF',
  border: '#79747E',
  track: '#E6E0E9',
  trackOn: '#CFBDFE',
};

const darkColors: Colors = {
  background: '#141218',
  text: '#E6E0E9',
  main: '#CFBDFE',
  onMain: '#36275D',
  border: '#938F99',
  track: '#36343B',
  trackOn: '#4D3D75',
};

const styles = StyleSheet.create({
  page: {flexGrow: 1, paddingHorizontal: 16, gap: 12},
  title: {fontSize: 28},
  heading: {fontSize: 18, fontWeight: '500', marginTop: 16},
  body: {fontSize: 18},
  button: {
    minHeight: 48,
    borderRadius: 24,
    borderWidth: 1,
    paddingHorizontal: 24,
    paddingVertical: 12,
    alignItems: 'center',
    justifyContent: 'center',
  },
  buttonLabel: {fontSize: 16, fontWeight: '500', textAlign: 'center'},
  pressed: {opacity: 0.7},
  row: {minHeight: 48, flexDirection: 'row', alignItems: 'center', gap: 16},
  rowLabel: {flex: 1},
});
