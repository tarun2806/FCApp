import React, { useEffect, useRef } from 'react';
import { AccessibilityInfo, Animated, AppState, Easing, Pressable, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';

/**
 * Code-based native animated splash screen for Farmers2Customers mobile.
 * Uses native-driver Animated transforms/opacities so the UI thread stays smooth.
 */
export default function AnimatedSplashScreen({ errorMessage = '', onRetry, onComplete }) {
  const fSlide = useRef(new Animated.Value(-24)).current;
  const fOpacity = useRef(new Animated.Value(0)).current;
  const twoScale = useRef(new Animated.Value(0.6)).current;
  const twoOpacity = useRef(new Animated.Value(0)).current;
  const cSlide = useRef(new Animated.Value(24)).current;
  const cOpacity = useRef(new Animated.Value(0)).current;
  const leafScale = useRef(new Animated.Value(0)).current;
  const lineScale = useRef(new Animated.Value(0)).current;
  const basketX = useRef(new Animated.Value(-46)).current;
  const basketOpacity = useRef(new Animated.Value(0)).current;
  const wordOpacity = useRef(new Animated.Value(0)).current;
  const wordY = useRef(new Animated.Value(10)).current;
  const tagOpacity = useRef(new Animated.Value(0)).current;
  const dot1 = useRef(new Animated.Value(0.4)).current;
  const dot2 = useRef(new Animated.Value(0.4)).current;
  const dot3 = useRef(new Animated.Value(0.4)).current;

  useEffect(() => {
    let dotLoop = null;
    let mounted = true;

    const run = async () => {
      const reduced = await AccessibilityInfo.isReduceMotionEnabled().catch(() => false);
      if (!mounted) return;

      if (reduced) {
        fSlide.setValue(0); fOpacity.setValue(1);
        twoScale.setValue(1); twoOpacity.setValue(1);
        cSlide.setValue(0); cOpacity.setValue(1);
        leafScale.setValue(1); lineScale.setValue(1);
        basketX.setValue(36); basketOpacity.setValue(1);
        wordOpacity.setValue(1); wordY.setValue(0);
        tagOpacity.setValue(1);
        dot1.setValue(1); dot2.setValue(1); dot3.setValue(1);
        onComplete?.();
        return;
      }

      Animated.sequence([
        Animated.parallel([
          Animated.timing(fSlide, { toValue: 0, duration: 380, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(fOpacity, { toValue: 1, duration: 360, useNativeDriver: true }),
          Animated.timing(twoScale, { toValue: 1, duration: 380, delay: 90, easing: Easing.out(Easing.back(1.2)), useNativeDriver: true }),
          Animated.timing(twoOpacity, { toValue: 1, duration: 340, delay: 90, useNativeDriver: true }),
          Animated.timing(cSlide, { toValue: 0, duration: 380, delay: 60, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(cOpacity, { toValue: 1, duration: 360, delay: 60, useNativeDriver: true }),
          Animated.spring(leafScale, { toValue: 1, friction: 6, tension: 80, useNativeDriver: true }),
        ]),
        Animated.parallel([
          Animated.timing(lineScale, { toValue: 1, duration: 340, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(basketOpacity, { toValue: 1, duration: 220, useNativeDriver: true }),
          Animated.timing(basketX, { toValue: 38, duration: 750, easing: Easing.inOut(Easing.cubic), useNativeDriver: true }),
          Animated.timing(wordOpacity, { toValue: 1, duration: 360, delay: 120, useNativeDriver: true }),
          Animated.timing(wordY, { toValue: 0, duration: 360, delay: 120, easing: Easing.out(Easing.cubic), useNativeDriver: true }),
          Animated.timing(tagOpacity, { toValue: 1, duration: 360, delay: 260, useNativeDriver: true }),
        ]),
      ]).start(({ finished }) => {
        if (finished && mounted) onComplete?.();
      });

      const pulse = (val, delay) => Animated.sequence([
        Animated.delay(delay),
        Animated.timing(val, { toValue: 1, duration: 380, useNativeDriver: true }),
        Animated.timing(val, { toValue: 0.35, duration: 380, useNativeDriver: true }),
      ]);
      dotLoop = Animated.loop(Animated.parallel([pulse(dot1, 0), pulse(dot2, 160), pulse(dot3, 320)]));
      dotLoop.start();
    };

    run();

    const sub = AppState.addEventListener('change', (state) => {
      if (state === 'active') dotLoop?.start();
      else dotLoop?.stop();
    });

    return () => {
      mounted = false;
      dotLoop?.stop();
      sub.remove();
    };
  }, [basketOpacity, basketX, cOpacity, cSlide, dot1, dot2, dot3, fOpacity, fSlide, leafScale, lineScale, tagOpacity, twoOpacity, twoScale, wordOpacity, wordY]);

  return (
    <SafeAreaView style={styles.container} edges={['top', 'bottom']}>
      {/* Scene 1: Decorative organic leaf shapes */}
      <View style={styles.leafTopLeft} pointerEvents="none">
        <Ionicons name="leaf" size={92} color="rgba(117, 184, 67, 0.16)" />
      </View>
      <View style={styles.leafBottomRight} pointerEvents="none">
        <Ionicons name="leaf" size={110} color="rgba(23, 107, 58, 0.10)" />
      </View>

      {/* Scene 2: Animated F2C Vector Logo */}
      <View style={styles.logoCard}>
        <View style={styles.sunArc} />
        <Animated.View style={[styles.leafAccent, { transform: [{ scale: leafScale }] }]}>
          <Ionicons name="leaf" size={24} color="#75B843" />
        </Animated.View>
        <View style={styles.monogramRow}>
          <Animated.Text style={[styles.letterGreen, { opacity: fOpacity, transform: [{ translateX: fSlide }] }]}>F</Animated.Text>
          <Animated.Text style={[styles.letterOrange, { opacity: twoOpacity, transform: [{ scale: twoScale }] }]}>2</Animated.Text>
          <Animated.Text style={[styles.letterGreen, { opacity: cOpacity, transform: [{ translateX: cSlide }] }]}>C</Animated.Text>
        </View>
        <Animated.View style={[styles.fieldLine, { transform: [{ scaleX: lineScale }] }]} />
      </View>

      {/* Scene 3: Farm-to-Home Story */}
      <View style={styles.storyRow}>
        <View style={styles.node}>
          <Ionicons name="leaf-outline" size={22} color="#176B3A" />
        </View>
        <View style={styles.pathTrack}>
          <View style={styles.pathLine} />
          <Animated.View style={[styles.basketPill, { opacity: basketOpacity, transform: [{ translateX: basketX }] }]}>
            <Ionicons name="basket" size={18} color="#FFFFFF" />
          </Animated.View>
        </View>
        <View style={styles.node}>
          <Ionicons name="home" size={22} color="#104D2C" />
        </View>
      </View>

      {/* Scene 4 & 5: Brand Name & Tagline */}
      <Animated.Text style={[styles.brandName, { opacity: wordOpacity, transform: [{ translateY: wordY }] }]}>
        Farmers<Text style={styles.brandTwo}>2</Text>Customers
      </Animated.Text>
      <Animated.Text style={[styles.tagline, { opacity: tagOpacity }]}>
        From Farmers to Your Doorstep
      </Animated.Text>

      {/* Scene 6: Loader or Error Retry */}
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
          <Animated.View style={[styles.dot, { backgroundColor: '#176B3A', opacity: dot1 }]} />
          <Animated.View style={[styles.dot, { backgroundColor: '#75B843', opacity: dot2 }]} />
          <Animated.View style={[styles.dot, { backgroundColor: '#F59A23', opacity: dot3 }]} />
        </View>
      )}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#FAF8F0', alignItems: 'center', justifyContent: 'center', paddingHorizontal: 24 },
  leafTopLeft: { position: 'absolute', top: 32, left: -16, transform: [{ rotate: '18deg' }] },
  leafBottomRight: { position: 'absolute', bottom: 28, right: -18, transform: [{ rotate: '-24deg' }] },
  logoCard: { alignItems: 'center', paddingTop: 18, paddingBottom: 8 },
  sunArc: { position: 'absolute', top: 0, width: 108, height: 54, borderTopLeftRadius: 54, borderTopRightRadius: 54, borderWidth: 4, borderBottomWidth: 0, borderColor: '#F59A23' },
  leafAccent: { position: 'absolute', top: 8, left: -10, transform: [{ rotate: '-18deg' }] },
  monogramRow: { flexDirection: 'row', alignItems: 'baseline', gap: 2, marginTop: 12 },
  letterGreen: { fontSize: 48, fontWeight: '900', color: '#104D2C', letterSpacing: -1 },
  letterOrange: { fontSize: 50, fontWeight: '900', color: '#F59A23' },
  fieldLine: { width: 112, height: 4, borderRadius: 999, backgroundColor: '#176B3A', marginTop: 2 },
  storyRow: { flexDirection: 'row', alignItems: 'center', width: 220, marginTop: 20, marginBottom: 18 },
  node: { width: 38, height: 38, borderRadius: 19, backgroundColor: '#EAF5ED', alignItems: 'center', justifyContent: 'center' },
  pathTrack: { flex: 1, height: 28, justifyContent: 'center', alignItems: 'center' },
  pathLine: { width: '100%', height: 2, borderStyle: 'dashed', borderWidth: 1, borderColor: 'rgba(23,107,58,0.35)' },
  basketPill: { position: 'absolute', width: 28, height: 28, borderRadius: 14, backgroundColor: '#176B3A', alignItems: 'center', justifyContent: 'center' },
  brandName: { fontSize: 24, fontWeight: '800', color: '#104D2C', letterSpacing: -0.3 },
  brandTwo: { color: '#F59A23' },
  tagline: { fontSize: 13, fontWeight: '600', color: '#176B3A', marginTop: 4 },
  loaderRow: { flexDirection: 'row', gap: 8, marginTop: 24 },
  dot: { width: 9, height: 9, borderRadius: 5 },
  errorBox: { marginTop: 20, alignItems: 'center', gap: 10 },
  errorText: { fontSize: 13, color: '#D94B4B', textAlign: 'center' },
  retryBtn: { backgroundColor: '#176B3A', borderRadius: 999, paddingHorizontal: 22, paddingVertical: 10 },
  retryText: { color: '#FFFFFF', fontWeight: '700', fontSize: 13 },
});
