import React, { useEffect, useRef, useState } from 'react';
import { Alert, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { Image } from 'expo-image';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useNavigation } from '@react-navigation/native';

import { useAuth } from '../lib/auth';
import BrandWordmark from '../components/BrandWordmark';
import { COLORS } from '../lib/format';
import { PrimaryButton, SecondaryButton, Input } from '../components/ui';

const RESEND_SECS = 30;

export default function LoginScreen() {
  const navigation = useNavigation();
  const { requestOtp, verifyOtp } = useAuth();
  const [step, setStep] = useState('phone'); // phone | otp
  const [phone, setPhone] = useState('');
  const [otp, setOtp] = useState(['', '', '', '', '', '']);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [resendIn, setResendIn] = useState(0);
  const inputs = useRef([]);

  useEffect(() => {
    if (resendIn <= 0) return;
    const t = setTimeout(() => setResendIn((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [resendIn]);

  const sendOtp = async () => {
    const digits = phone.replace(/\D/g, '');
    if (digits.length !== 10) { setError('Enter a valid 10-digit mobile number'); return; }
    setBusy(true); setError('');
    try {
      await requestOtp(`+91${digits}`);
      setPhone(`+91${digits}`);
      setStep('otp');
      setResendIn(RESEND_SECS);
      setTimeout(() => inputs.current[0]?.focus(), 100);
    } catch (e) {
      setError(e.message || 'Could not send OTP');
      if (e.status === 429 && e.details?.retryAfterSeconds) setResendIn(e.details.retryAfterSeconds);
    } finally { setBusy(false); }
  };

  const onOtpChange = (i, val) => {
    const digits = val.replace(/\D/g, '').slice(-1);
    const next = [...otp]; next[i] = digits; setOtp(next);
    setError('');
    if (digits && i < 5) inputs.current[i + 1]?.focus();
    if (digits && i === 5) verify(next.map((d, j) => (j === i ? digits : d)).join(''));
  };

  const onOtpKey = (i, e) => {
    if (e.nativeEvent.key === 'Backspace' && !otp[i] && i > 0) inputs.current[i - 1]?.focus();
  };

  const verify = async (code) => {
    if (busy) return;
    if (code.length !== 6) { setError('Enter the 6-digit code'); return; }
    setBusy(true); setError('');
    try {
      await verifyOtp(phone, code);
      if (navigation.canGoBack()) navigation.goBack();
      else navigation.navigate('Main');
    } catch (e) {
      setError(e.message || 'Invalid OTP');
      setOtp(['', '', '', '', '', '']);
      inputs.current[0]?.focus();
    } finally { setBusy(false); }
  };

  const resend = async () => {
    if (busy || resendIn > 0) return;
    setBusy(true); setError('');
    try {
      await requestOtp(phone);
      setResendIn(RESEND_SECS);
    } catch (e) { setError(e.message || 'Could not resend OTP'); }
    finally { setBusy(false); }
  };

  return (
    <SafeAreaView style={styles.safe} edges={['top', 'bottom']}>
      <KeyboardAvoidingView style={styles.flex} behavior={Platform.OS === 'ios' ? 'padding' : 'height'}>
        <ScrollView contentContainerStyle={{ flexGrow: 1, justifyContent: 'center' }} keyboardShouldPersistTaps="handled">
        <View style={styles.brand}>
          <Image source={require('../../assets/app-icon.png')} style={styles.logoImg} contentFit="contain" />
          <BrandWordmark />
        </View>

        <View style={styles.card}>
          {step === 'phone' ? (
            <>
              <Text style={styles.h}>Sign in or create account</Text>
              <Text style={styles.muted}>We'll send a one-time code to your mobile number.</Text>
              <View style={{ marginTop: 16 }}>
                <Input
                  placeholder="10-digit mobile number"
                  keyboardType="phone-pad"
                  maxLength={10}
                  value={phone.replace(/\D/g, '').slice(-10)}
                  onChangeText={(v) => setPhone(v.replace(/\D/g, '').slice(0, 10))}
                  autoFocus
                />
              </View>
              {!!error && <Text style={styles.error}>{error}</Text>}
              <View style={{ marginTop: 12 }}>
                <PrimaryButton title="Send OTP" onPress={sendOtp} loading={busy} disabled={phone.replace(/\D/g, '').length !== 10} />
              </View>
            </>
          ) : (
            <>
              <Text style={styles.h}>Enter OTP</Text>
              <Text style={styles.muted}>Sent to {phone}</Text>
              <View style={styles.otpRow}>
                {otp.map((d, i) => (
                  <TextInput
                    key={i}
                    ref={(r) => (inputs.current[i] = r)}
                    style={[styles.otpBox, d ? styles.otpBoxFilled : null, error ? styles.otpBoxError : null]}
                    value={d}
                    onChangeText={(v) => onOtpChange(i, v)}
                    onKeyPress={(e) => onOtpKey(i, e)}
                    keyboardType="number-pad"
                    maxLength={1}
                    selectTextOnFocus
                  />
                ))}
              </View>
              {!!error && <Text style={styles.error}>{error}</Text>}
              <View style={{ marginTop: 16 }}>
                <PrimaryButton title={busy ? 'Verifying…' : 'Verify & sign in'} onPress={() => verify(otp.join(''))} loading={busy} />
              </View>
              <View style={{ marginTop: 12, alignItems: 'center' }}>
                {resendIn > 0 ? (
                  <Text style={styles.muted}>Resend OTP in {resendIn}s</Text>
                ) : (
                  <Pressable onPress={resend} disabled={busy}><Text style={styles.link}>Resend OTP</Text></Pressable>
                )}
                <Pressable onPress={() => { setStep('phone'); setOtp(['', '', '', '', '', '']); setError(''); }} style={{ marginTop: 8 }}>
                  <Text style={styles.link}>Change number</Text>
                </Pressable>
              </View>
            </>
          )}
        </View>

        <Text style={styles.foot}>By continuing you agree to our Terms & Privacy Policy</Text>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1, backgroundColor: COLORS.brandSoft },
  flex: { flex: 1, justifyContent: 'center', padding: 20 },
  brand: { alignItems: 'center', marginBottom: 24 },
  logoImg: { width: 72, height: 72, borderRadius: 18 },
  title: { fontSize: 22, fontWeight: '800', color: COLORS.brand, marginTop: 8 },
  sub: { fontSize: 13, color: COLORS.inkSoft, marginTop: 4, textAlign: 'center' },
  card: { backgroundColor: '#fff', borderRadius: 16, padding: 20, borderWidth: 1, borderColor: COLORS.line },
  h: { fontSize: 17, fontWeight: '700', color: COLORS.ink },
  muted: { fontSize: 13, color: COLORS.muted, marginTop: 4 },
  error: { color: COLORS.danger, fontSize: 12, marginTop: 8 },
  link: { color: COLORS.brand, fontWeight: '600', fontSize: 13 },
  foot: { textAlign: 'center', fontSize: 11, color: COLORS.muted, marginTop: 20 },
  otpRow: { flexDirection: 'row', gap: 8, marginTop: 20, justifyContent: 'center' },
  otpBox: {
    width: 46, height: 52, borderWidth: 1.5, borderColor: COLORS.line, borderRadius: 10,
    textAlign: 'center', fontSize: 20, fontWeight: '700', color: COLORS.ink, backgroundColor: '#fff',
  },
  otpBoxFilled: { borderColor: COLORS.brand, backgroundColor: COLORS.brandSoft },
  otpBoxError: { borderColor: COLORS.danger },
});
