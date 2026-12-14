import React from 'react';
import { StyleSheet, Text, View } from 'react-native';

import { COLORS } from '../lib/format';
import { PrimaryButton } from './ui';

/**
 * Production React ErrorBoundary.
 *
 * Captures unexpected render errors without logging tokens, OTPs, passwords,
 * or personal customer data, and offers a safe recovery action.
 */
export default class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false };
  }

  static getDerivedStateFromError() {
    return { hasError: true };
  }

  componentDidCatch(error) {
    // Privacy-safe diagnostic log: error name/message only, never user/session payloads.
    if (typeof console !== 'undefined' && console.error) {
      console.error('[ErrorBoundary]', error?.name || 'Error', error?.message || 'Unexpected UI error');
    }
  }

  render() {
    if (this.state.hasError) {
      return (
        <View style={styles.wrap}>
          <Text style={styles.title}>Something went wrong</Text>
          <Text style={styles.body}>
            Farmers2Customers ran into an unexpected display issue. Your cart and account are safe.
          </Text>
          <PrimaryButton title="Reload screen" onPress={() => this.setState({ hasError: false })} />
        </View>
      );
    }
    return this.props.children;
  }
}

const styles = StyleSheet.create({
  wrap: {
    flex: 1,
    backgroundColor: COLORS.canvas,
    alignItems: 'center',
    justifyContent: 'center',
    padding: 24,
    gap: 12,
  },
  title: { fontSize: 20, fontWeight: '800', color: COLORS.ink, textAlign: 'center' },
  body: { fontSize: 14, color: COLORS.muted, textAlign: 'center', marginBottom: 8 },
});
