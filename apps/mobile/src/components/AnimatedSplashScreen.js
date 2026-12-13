import React, { useEffect, useRef } from 'react';
import { AccessibilityInfo, Animated, AppState, Easing, Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';

/**
 * Premium native animated splash screen for Farmers2Customers mobile:
 * - Warm cream-mint aesthetic with floating organic leaves
 * - Orbiting circular ring around italicized F2C with twin sprouting leaves & orange swoosh
 * - 3-dot harvest loader & 3s post-animation hold before entering the app
 */
export default function AnimatedSplashScreen({ errorMessage = '', onRetry, onComplete }) {
  const ringOpacity = useRef(new Animated.Value(0)).current;
  const ringScale = useRef(new Animated.Value(0.85)).current;
  const ringRotate = useRef(new Animated.Value(0)).current;
  const fSlide = useRef(new Animated.Value(-28)).current;
  const fOpacity = useRef(new Animated.Value(0)).current;
  const twoScale = useRef(new Animated.Value(0.6)).current;
  const twoOpacity = useRef(new Animated.Value(0)).current;
  const cSlide = useRef(new Animated.Value(28)).current;
  const cOpacity = useRef(new Animated.Value(0)).current;
  const leafScale = useRef(new Animated.Value(0)).current;
  const swooshScale = useRef(new Animated.Value(0)).current;
  const wordOpacity = useRef(new Animated.Value(0)).current;
  const wordY = useRef(new Animated.Value(10)).current;
  const tagOpacity = useRef(new Animated.Value(0)).current;
  const dot1 = useRef(new Animated.Value(0.4)).current;
  const dot2 = useRef(new Animated.Value(0.4)).current;
  const dot3 = useRef(new Animated.Value(0.4)).current;

  useEffect(() => {
    let dotLoop = null;
    let ringLoop = null;
    let holdTimer = null;
    let mounted = true;

    const run = async () => {
      const reduced = await AccessibilityInfo.isReduceMotionEnabled().catch(() => false);
      if (!mounted) return;

      if (reduced) {
        ringOpacity.setValue(1); ringScale.setValue(1);
        fSlide.setValue(0); fOpacity.setValue(1);
        twoScale.setValue(1); twoOpacity.setValue(1);
        cSlide.setValue(0); cOpacity.setValue(1);
        leafScale.setValue(1); swooshScale.setValue(1);
        wordOpacity.setValue(1); wordY.setValue(0);
        tagOpacity.setValue(1);
        dot1.setValue(1); dot2.setValue(1); dot3.setValue(1);
        holdTimer = setTimeout(() => { if (mounted) onComplete?.(); }, 400);
        return;
      }

      ringLoop = Animated.loop(
        Animated.timing(ringRotate, {
          toValue: 1,
          duration: 14000,
          easing: Easing.linear,
          useNativeDriver: true,
        }),
      );
      ringLoop.start();

      Animated.sequence([
        Animated.parallel([
          Animated.timing(ringOpacity, { toValue: 1, duration: 550, useNativeDriver: true }),
          Animated.timing(ringScale, { toValue: 1, duration: 650, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(fSlide, { toValue: 0, duration: 520, delay: 180, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(fOpacity, { toValue: 1, duration: 480, delay: 180, useNativeDriver: true }),
          Animated.timing(twoScale, { toValue: 1, duration: 520, delay: 320, easing: Easing.out(Easing.back(1.25)), useNativeDriver: true }),
          Animated.timing(twoOpacity, { toValue: 1, duration: 460, delay: 320, useNativeDriver: true }),
          Animated.timing(cSlide, { toValue: 0, duration: 520, delay: 440, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(cOpacity, { toValue: 1, duration: 480, delay: 440, useNativeDriver: true }),
        ]),
        Animated.parallel([
          Animated.spring(leafScale, { toValue: 1, friction: 6, tension: 80, useNativeDriver: true }),
          Animated.timing(swooshScale, { toValue: 1, duration: 550, delay: 120, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(wordOpacity, { toValue: 1, duration: 500, delay: 220, useNativeDriver: true }),
          Animated.timing(wordY, { toValue: 0, duration: 500, delay: 220, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(tagOpacity, { toValue: 1, duration: 480, delay: 420, useNativeDriver: true }),
        ]),
      ]).start(({ finished }) => {
        if (finished && mounted) {
          holdTimer = setTimeout(() => { if (mounted) onComplete?.(); }, 3000);
        }
      });

      const pulse = (val, delay) =>
        Animated.sequence([
          Animated.delay(delay),
          Animated.timing(val, { toValue: 1, duration: 400, useNativeDriver: true }),
          Animated.timing(val, { toValue: 0.35, duration: 400, useNativeDriver: true }),
        ]);
      dotLoop = Animated.loop(Animated.parallel([pulse(dot1, 0), pulse(dot2, 160), pulse(dot3, 320)]));
      dotLoop.start();
    };

    run();

    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') {
        dotLoop?.start();
        ringLoop?.start();
      } else {
        dotLoop?.stop();
        ringLoop?.stop();
      }
    });

    return () => {
      mounted = false;
      if (holdTimer) clearTimeout(holdTimer);
      dotLoop?.stop();
      ringLoop?.stop();
      sub.remove();
    };
  }, [cOpacity, cSlide, dot1, dot2, dot3, fOpacity, fSlide, leafScale, onComplete, ringOpacity, ringRotate, ringScale, swooshScale, tagOpacity, twoOpacity, twoScale, wordOpacity, wordY]);

  const spin = ringRotate.interpolate({ inputRange: [0, 1], outputRange: ['0deg', '360deg'] });

  return (
    <SafeAreaView style={styles.container} edges={['top', 'bottom']}>
      {/* Soft floating organic leaves */}
      <View style={styles.leafTopLeft} pointerEvents="none">
        <Ionicons name="leaf" size={64} color="rgba(91, 179, 36, 0.25)" />
      </View>
      <View style={styles.leafTopRight} pointerEvents="none">
        <Ionicons name="leaf" size={44} color="rgba(117, 184, 67, 0.20)" />
      </View>
      <View style={styles.leafBottomLeft} pointerEvents="none">
        <Ionicons name="leaf" size={48} color="rgba(101, 163, 13, 0.20)" />
      </View>
      <View style={styles.leafBottomRight} pointerEvents="none">
        <Ionicons name="leaf" size={68} color="rgba(78, 168, 24, 0.24)" />
      </View>

      {/* Orbital ring + F2C centerpiece */}
      <View style={styles.orbitalWrap}>
        <Animated.View
          style={[
            styles.orbitalRing,
            { opacity: ringOpacity, transform: [{ scale: ringScale }, { rotate: spin }] },
          ]}
          pointerEvents="none"
        >
          <View style={styles.orbitalArrowDot} />
        </Animated.View>

        <View style={styles.logoCard}>
          {/* Twin sprouting leaves above 2 */}
          <Animated.View style={[styles.twinLeaves, { transform: [{ scale: leafScale }] }]}>
            <Ionicons name="leaf" size={26} color="#4EA818" style={{ transform: [{ scaleX: -1 }, { rotate: '14deg' }] }} />
            <Ionicons name="leaf" size={22} color="#228B55" style={{ transform: [{ rotate: '14deg' }], marginLeft: -4, marginTop: 3 }} />
          </Animated.View>

          <View style={styles.monogramRow}>
            <Animated.Text style={[styles.letterGreen, { opacity: fOpacity, transform: [{ translateX: fSlide }, { skewX: '-10deg' }] }]}>F</Animated.Text>
            <Animated.Text style={[styles.letterOrange, { opacity: twoOpacity, transform: [{ scale: twoScale }, { skewX: '-10deg' }] }]}>2</Animated.Text>
            <Animated.Text style={[styles.letterGreen, { opacity: cOpacity, transform: [{ translateX: cSlide }, { skewX: '-10deg' }] }]}>C</Animated.Text>
          </View>

          {/* Curved orange swoosh */}
          <Animated.View style={[styles.swoosh, { transform: [{ scaleX: swooshScale }] }]} />
        </View>
      </View>

      {/* Wordmark & Tagline */}
      <Animated.Text style={[styles.brandName, { opacity: wordOpacity, transform: [{ translateY: wordY }] }]}>
        Farmers<Text style={styles.brandTwo}>2</Text>Customers
      </Animated.Text>
      <Animated.Text style={[styles.tagline, { opacity: tagOpacity }]}>
        From Farmers to Your Doorstep
      </Animated.Text>

      {/* 3-dot harvest loader or error retry */}
      {errorMessage ? (
        <View style={styles.errorBox}>
          <Text style={styles.errorText}>{errorMessage}</Text>
          {onRetry && (
            <Pressable onPress={onRetry} style={styles.retryBtn}>
              <Text style={styles.retryText}>Retry</Text>
            </Pressable>
          )}
        </View>
      ) : (
        <View style={styles.loaderRow}>
          <Animated.View style={[styles.dot, { backgroundColor: '#2E8B22', opacity: dot1 }]} />
          <Animated.View style={[styles.dot, { backgroundColor: '#A3D633', opacity: dot2 }]} />
          <Animated.View style={[styles.dot, { backgroundColor: '#D8E88C', opacity: dot3 }]} />
        </View>
      )}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#FAF9F0', alignItems: 'center', justifyContent: 'center', paddingHorizontal: 24 },
  leafTopLeft: { position: 'absolute', top: 72, left: -12, transform: [{ rotate: '28deg' }] },
  leafTopRight: { position: 'absolute', top: 44, right: 32, transform: [{ rotate: '-35deg' }] },
  leafBottomLeft: { position: 'absolute', bottom: 96, left: 32, transform: [{ rotate: '50deg' }] },
  leafBottomRight: { position: 'absolute', bottom: 64, right: 16, transform: [{ rotate: '-22deg' }] },
  orbitalWrap: { width: 224, height: 224, alignItems: 'center', justifyContent: 'center' },
  orbitalRing: {
    position: 'absolute',
    width: 212,
    height: 212,
    borderRadius: 106,
    borderWidth: 2,
    borderColor: 'rgba(101, 163, 13, 0.45)',
    borderRightColor: 'rgba(245, 158, 11, 0.35)',
    borderBottomColor: 'rgba(101, 163, 13, 0.15)',
  },
  orbitalArrowDot: {
    position: 'absolute',
    right: -4,
    top: '50%',
    width: 8,
    height: 8,
    borderRadius: 4,
    backgroundColor: '#65A30D',
  },
  logoCard: { alignItems: 'center', justifyContent: 'center' },
  twinLeaves: { flexDirection: 'row', alignItems: 'center', marginBottom: -8 },
  monogramRow: { flexDirection: 'row', alignItems: 'baseline' },
  letterGreen: { fontSize: 54, fontWeight: '900', color: '#1E7E22', letterSpacing: -2 },
  letterOrange: { fontSize: 58, fontWeight: '900', color: '#F5820D', marginHorizontal: 1 },
  swoosh: { marginTop: 2, width: 120, height: 4, borderRadius: 4, backgroundColor: '#F5820D' },
  brandName: { marginTop: 8, fontSize: 23, fontWeight: '800', color: '#104D2C', letterSpacing: -0.4 },
  brandTwo: { color: '#F5820D' },
  tagline: { marginTop: 4, fontSize: 12.5, fontStyle: 'italic', fontWeight: '500', color: '#176B3A', letterSpacing: 0.3 },
  loaderRow: { position: 'absolute', bottom: 48, flexDirection: 'row', gap: 10 },
  dot: { width: 10, height: 10, borderRadius: 5 },
  errorBox: { marginTop: 20, alignItems: 'center', gap: 10 },
  errorText: { fontSize: 13, color: '#D94B4B', textAlign: 'center', fontWeight: '600' },
  retryBtn: { backgroundColor: '#176B3A', paddingHorizontal: 20, paddingVertical: 10, borderRadius: 999 },
  retryText: { color: '#FFFFFF', fontWeight: '700', fontSize: 13 },
});
