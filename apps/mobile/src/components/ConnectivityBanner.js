import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';

import { COLORS } from '../lib/format';

/** Floating connectivity banner — rendered above the navigator with safe-area top padding. */
export function ConnectivityBanner({ online, checking, onRetry }) {
  const insets = useSafeAreaInsets();
  if (online) return null;
  return (
    <View style={[styles.wrap, { paddingTop: Math.max(insets.top, 6) }]}>
      <View style={styles.banner}>
        <Text style={styles.text}>
          {checking ? 'Checking connection…' : "You're offline — browsing may show saved data."}
        </Text>
        {onRetry ? (
          <Pressable onPress={onRetry} hitSlop={8}>
            <Text style={styles.retry}>Retry</Text>
          </Pressable>
        ) : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { paddingHorizontal: 12 },
  banner: {
    flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8,
    backgroundColor: COLORS.warningSoft, borderWidth: 1, borderColor: '#e5c07b',
    borderRadius: 10, paddingHorizontal: 12, paddingVertical: 8,
  },
  text: { flex: 1, fontSize: 12, color: COLORS.warning, fontWeight: '600' },
  retry: { fontSize: 12, color: COLORS.warning, fontWeight: '800', textDecorationLine: 'underline' },
});
