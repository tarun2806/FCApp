import React from 'react';
import { Alert, Linking, ScrollView, StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';

import { useAuth } from '../lib/auth';
import { COLORS } from '../lib/format';
import { Badge, Card, H2, Muted, PrimaryButton, SecondaryButton } from '../components/ui';

const LINKS = [
  ['Addresses', 'Addresses', 'Delivery addresses & defaults', '📍'],
  ['Wishlist', 'Wishlist', 'Saved products at your outlet', '♥'],
  ['Notifications', 'Notifications', 'Order updates and alerts', '🔔'],
  ['NotificationPrefs', 'Notification preferences', 'Choose which alerts you receive', '🔕'],
  ['Suggest', 'Suggest a product', 'Request a product we should stock', '💡'],
  ['Support', 'Support', 'Tickets and help', '💬'],
];

export default function ProfileScreen() {
  const navigation = useNavigation();
  const { user, isAuthed, logout, ready } = useAuth();

  if (!ready) return <View style={{ flex: 1, justifyContent: 'center' }}><Muted style={{ textAlign: 'center' }}>Loading…</Muted></View>;

  if (!isAuthed) {
    return (
      <ScrollView contentContainerStyle={styles.wrap}>
        <Card style={{ alignItems: 'center', paddingVertical: 32 }}>
          <Text style={{ fontSize: 48 }}>👤</Text>
          <Text style={styles.name}>Guest</Text>
          <Muted style={{ textAlign: 'center', marginTop: 4 }}>Sign in to sync your cart, orders and wishlist.</Muted>
          <View style={{ alignSelf: 'stretch', marginTop: 16, gap: 10 }}>
            <PrimaryButton title="Sign in" onPress={() => navigation.getParent()?.navigate('Login')} />
          </View>
        </Card>
      </ScrollView>
    );
  }

  const name = user?.fullName || 'Customer';

  const confirmLogout = () => {
    Alert.alert('Sign out', 'Sign out of this device?', [
      { text: 'Cancel', style: 'cancel' },
      { text: 'Sign out', style: 'destructive', onPress: async () => { await logout(); } },
    ]);
  };

  return (
    <ScrollView contentContainerStyle={styles.wrap}>
      <Card style={{ flexDirection: 'row', alignItems: 'center', gap: 14 }}>
        <View style={styles.avatar}><Text style={styles.avatarText}>{(name.trim()[0] || 'C').toUpperCase()}</Text></View>
        <View style={{ flex: 1 }}>
          <Text style={styles.name}>{name}</Text>
          <Muted>{user?.email || user?.phone || ''}</Muted>
          <View style={{ flexDirection: 'row', gap: 6, marginTop: 6 }}>
            <Badge tone="brand">{(user?.roles || ['CUSTOMER'])[0]}</Badge>
          </View>
        </View>
      </Card>

      <H2 style={{ marginTop: 18 }}>Your account</H2>
      <View style={{ gap: 8 }}>
        {LINKS.map(([route, title, sub, icon]) => (
          <Card key={route} onPress={() => navigation.navigate(route)} style={styles.linkRow}>
            <Text style={{ fontSize: 20 }}>{icon}</Text>
            <View style={{ flex: 1 }}>
              <Text style={styles.linkTitle}>{title}</Text>
              <Muted>{sub}</Muted>
            </View>
            <Text style={{ color: COLORS.muted }}>›</Text>
          </Card>
        ))}
        <Card onPress={() => navigation.navigate('Login')} style={styles.linkRow}>
          <Text style={{ fontSize: 20 }}>✏️</Text>
          <View style={{ flex: 1 }}>
            <Text style={styles.linkTitle}>Edit profile</Text>
            <Muted>Name, email and sign-in details</Muted>
          </View>
          <Text style={{ color: COLORS.muted }}>›</Text>
        </Card>
        <Card onPress={() => navigation.navigate('DeleteAccount')} style={styles.linkRow}>
          <Text style={{ fontSize: 20 }}>🗑️</Text>
          <View style={{ flex: 1 }}>
            <Text style={[styles.linkTitle, { color: COLORS.danger }]}>Delete Account</Text>
            <Muted>Permanently remove your account and data</Muted>
          </View>
          <Text style={{ color: COLORS.muted }}>›</Text>
        </Card>
      </View>

      <H2 style={{ marginTop: 18 }}>Legal & privacy</H2>
      <View style={{ gap: 8 }}>
        <Card onPress={() => Linking.openURL('https://farmers2customers.net/privacy-policy')} style={styles.linkRow}>
          <Text style={{ fontSize: 20 }}>🛡️</Text>
          <View style={{ flex: 1 }}>
            <Text style={styles.linkTitle}>Privacy Policy</Text>
            <Muted>How we collect, store, and protect your data</Muted>
          </View>
          <Text style={{ color: COLORS.muted }}>›</Text>
        </Card>
        <Card onPress={() => Linking.openURL('https://farmers2customers.net/terms')} style={styles.linkRow}>
          <Text style={{ fontSize: 20 }}>📄</Text>
          <View style={{ flex: 1 }}>
            <Text style={styles.linkTitle}>Terms & Conditions</Text>
            <Muted>Service terms, refunds, and delivery policy</Muted>
          </View>
          <Text style={{ color: COLORS.muted }}>›</Text>
        </Card>
      </View>

      <View style={{ marginTop: 20, gap: 10 }}>
        <SecondaryButton title="Sign out" onPress={confirmLogout} />
      </View>
    </ScrollView>
  );
}

const styles = StyleSheet.create({
  wrap: { padding: 16, paddingBottom: 40, gap: 4 },
  avatar: { width: 56, height: 56, borderRadius: 28, backgroundColor: COLORS.brandSoft, alignItems: 'center', justifyContent: 'center' },
  avatarText: { fontSize: 22, fontWeight: '800', color: COLORS.brand },
  name: { fontSize: 18, fontWeight: '800', color: COLORS.ink },
  linkRow: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  linkTitle: { fontSize: 15, fontWeight: '700', color: COLORS.ink },
});
