import React from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';

import { COLORS } from '../lib/format';

/** Floating connectivity banner — rendered above the navigator. */
export function ConnectivityBanner({ online, checking, onRetry }) {
  if (online) return null;
  return (
    <View style={styles.wrap}>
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
  wrap: { paddingHorizontal: 12, paddingTop: 6 },
  banner: {
    flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: 8,
    backgroundColor: COLORS.warningSoft, borderWidth: 1, borderColor: '#e5c07b',
    borderRadius: 10, paddingHorizontal: 12, paddingVertical: 8,
  },
  text: { flex: 1, fontSize: 12, color: COLORS.warning, fontWeight: '600' },
  retry: { fontSize: 12, color: COLORS.warning, fontWeight: '800', textDecorationLine: 'underline' },
});
