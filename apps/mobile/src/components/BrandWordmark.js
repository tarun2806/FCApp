import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';

/** Farmers2Customers wordmark with green divider, twin-leaf icon, and italic tagline. */
export default function BrandWordmark({ compact = false, tagline = 'From Farmers to Your Doorstep' }) {
  return (
    <View style={styles.wrap}>
      <Text style={[styles.title, compact && styles.titleCompact]} numberOfLines={1}>
        Farmers<Text style={styles.two}>2</Text>Customers
      </Text>
      <View style={[styles.dividerRow, compact && styles.dividerRowCompact]}>
        <View style={styles.line} />
        <View style={styles.leaves}>
          <Ionicons
            name="leaf"
            size={compact ? 9 : 11}
            color="#3C9A1E"
            style={{ transform: [{ scaleX: -1 }, { rotate: '12deg' }] }}
          />
          <Ionicons
            name="leaf"
            size={compact ? 10 : 12}
            color="#228B55"
            style={{ transform: [{ rotate: '12deg' }], marginLeft: -2 }}
          />
        </View>
        <View style={styles.line} />
      </View>
      <Text style={[styles.tagline, compact && styles.taglineCompact]} numberOfLines={1}>
        {tagline}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    alignItems: 'center',
    flexShrink: 1,
  },
  title: {
    fontSize: 20,
    fontWeight: '800',
    color: '#104D2C',
    letterSpacing: -0.4,
    lineHeight: 22,
  },
  titleCompact: {
    fontSize: 15,
    lineHeight: 17,
  },
  two: {
    color: '#F59A23',
  },
  dividerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    width: '100%',
    gap: 6,
    marginVertical: 3,
  },
  dividerRowCompact: {
    gap: 4,
    marginVertical: 2,
  },
  line: {
    flex: 1,
    height: 1.5,
    backgroundColor: '#3C9A1E',
    borderRadius: 1,
  },
  leaves: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  tagline: {
    fontSize: 11,
    fontStyle: 'italic',
    fontWeight: '500',
    color: '#104D2C',
    letterSpacing: 0.2,
  },
  taglineCompact: {
    fontSize: 9,
  },
});
