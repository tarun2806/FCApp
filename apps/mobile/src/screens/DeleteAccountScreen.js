import React, { useState } from 'react';
import { Alert, Linking, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';

import { api } from '../lib/api';
import { useAuth } from '../lib/auth';
import { unregisterStoredPushToken } from '../lib/notifications';
import { COLORS } from '../lib/format';
import { Card, H1, H2, Muted, PrimaryButton, SecondaryButton } from '../components/ui';

export default function DeleteAccountScreen({ navigation }) {
  const { user, isAuthed, logout } = useAuth();
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [done, setDone] = useState(false);

  const handleDelete = () => {
    if (confirm.trim() !== 'DELETE') return;
    Alert.alert(
      'Permanently delete account?',
      'This cannot be undone. Your profile, saved addresses, wishlist, and active sessions will be removed immediately.',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Delete forever',
          style: 'destructive',
          onPress: async () => {
            setBusy(true);
            setError('');
            try {
              await unregisterStoredPushToken(api).catch(() => {});
              await api('/users/me', { method: 'DELETE' });
              await logout();
              setDone(true);
            } catch (e) {
              setError(e?.message || 'Could not delete your account. Please try again.');
            } finally {
              setBusy(false);
            }
          },
        },
      ],
    );
  };

  if (done) {
    return (
      <ScrollView contentContainerStyle={styles.wrap}>
        <Card style={{ gap: 10 }}>
          <H1>Account deleted</H1>
          <Muted>
            Your Farmers2Customers profile, saved addresses, wishlist, active sessions, and notification preferences have
            been removed or anonymised.
          </Muted>
          <Muted>
            Order, payment, invoice, and refund records are retained as required by applicable tax and financial laws.
          </Muted>
          <PrimaryButton title="Return to Home" onPress={() => navigation.getParent()?.navigate('Home')} />
        </Card>
      </ScrollView>
    );
  }

  if (!isAuthed) {
    return (
      <ScrollView contentContainerStyle={styles.wrap}>
        <Card style={{ gap: 12 }}>
          <H1>Delete account</H1>
          <Muted>
            Sign in to delete your account directly in the app, or use the web deletion portal without signing in here.
          </Muted>
          <PrimaryButton title="Sign in" onPress={() => navigation.navigate('Login')} />
          <SecondaryButton
            title="Open web deletion page"
            onPress={() => Linking.openURL('https://farmers2customers.net/delete-account')}
          />
        </Card>
      </ScrollView>
    );
  }

  return (
    <ScrollView contentContainerStyle={styles.wrap} keyboardShouldPersistTaps="handled">
      <H1>Delete Account</H1>
      <Muted style={{ marginTop: 4 }}>
        Signed in as {user?.phone || user?.email || user?.fullName || 'Customer'}
      </Muted>

      <Card style={styles.warnCard}>
        <H2 style={{ color: COLORS.danger }}>What will be deleted</H2>
        <Text style={styles.bullet}>• Profile details (name, mobile number, email)</Text>
        <Text style={styles.bullet}>• Saved delivery addresses, wishlist, and active cart</Text>
        <Text style={styles.bullet}>• Active sessions (refresh tokens) and device push tokens</Text>
        <Text style={styles.bullet}>• Notification and marketing preferences</Text>
      </Card>

      <Card style={{ marginTop: 12, gap: 6 }}>
        <H2>What is retained for legal compliance</H2>
        <Muted>
          Past order, tax invoice, payment, and refund records are retained as required under Indian accounting, GST, and
          payment dispute regulations. Support tickets are retained without active contact identifiers where required.
        </Muted>
      </Card>

      <Card style={{ marginTop: 12, gap: 10 }}>
        <Text style={styles.label}>
          Type <Text style={styles.mono}>DELETE</Text> to confirm permanent deletion
        </Text>
        <TextInput
          style={styles.input}
          value={confirm}
          onChangeText={setConfirm}
          autoCapitalize="characters"
          autoCorrect={false}
          placeholder="DELETE"
          placeholderTextColor={COLORS.muted}
        />
        {!!error && <Text style={styles.error}>{error}</Text>}
        <PrimaryButton
          title={busy ? 'Deleting account…' : 'Permanently delete my account'}
          onPress={handleDelete}
          disabled={busy || confirm.trim() !== 'DELETE'}
          style={{ backgroundColor: COLORS.danger }}
        />
      </Card>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  wrap: { padding: 16, paddingBottom: 40 },
  warnCard: { marginTop: 14, borderColor: COLORS.danger, backgroundColor: '#FEF2F2', gap: 6 },
  bullet: { fontSize: 13, color: COLORS.ink, lineHeight: 20 },
  label: { fontSize: 14, fontWeight: '600', color: COLORS.ink },
  mono: { fontWeight: '800', color: COLORS.danger },
  input: {
    height: 44,
    borderRadius: 10,
    borderWidth: 1,
    borderColor: COLORS.line,
    backgroundColor: '#fff',
    paddingHorizontal: 12,
    fontSize: 15,
    color: COLORS.ink,
  },
  error: { fontSize: 13, color: COLORS.danger },
});
