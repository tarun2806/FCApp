import React, { useEffect } from 'react';
import { NavigationContainer, DefaultTheme } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useSafeAreaInsets, SafeAreaView } from 'react-native-safe-area-context';
import { Ionicons } from '@expo/vector-icons';

import { useAuth } from '../lib/auth';
import { COLORS } from '../lib/format';
import { useCart } from '../lib/cart';
import { useConnectivity } from '../lib/connectivity';
import { ConnectivityBanner } from '../components/ConnectivityBanner';
import AnimatedSplashScreen from '../components/AnimatedSplashScreen';
import LoginScreen from '../screens/LoginScreen';
import LocationScreen from '../screens/LocationScreen';
import HomeScreen from '../screens/HomeScreen';
import CategoriesScreen from '../screens/CategoriesScreen';
import CategoryProductsScreen from '../screens/CategoryProductsScreen';
import ProductScreen from '../screens/ProductScreen';
import CartScreen from '../screens/CartScreen';
import MigrationScreen from '../screens/MigrationScreen';
import CheckoutScreen from '../screens/CheckoutScreen';
import OrderConfirmedScreen from '../screens/OrderConfirmedScreen';
import OrdersScreen from '../screens/OrdersScreen';
import OrderDetailScreen from '../screens/OrderDetailScreen';
import ProfileScreen from '../screens/ProfileScreen';
import AddressesScreen from '../screens/AddressesScreen';
import WishlistScreen from '../screens/WishlistScreen';
import NotificationsScreen from '../screens/NotificationsScreen';
import NotificationPrefsScreen from '../screens/NotificationPrefsScreen';
import SupportScreen from '../screens/SupportScreen';
import SuggestScreen from '../screens/SuggestScreen';
import DeleteAccountScreen from '../screens/DeleteAccountScreen';

const Stack = createNativeStackNavigator();
const Tab = createBottomTabNavigator();

const linking = {
  prefixes: ['f2c://', 'https://farmers2customers.net'],
  config: {
    screens: {
      Main: {
        screens: {
          Home: {
            screens: {
              Product: 'p/:slug',
              Location: 'location',
            },
          },
          Orders: {
            screens: {
              OrderDetail: 'orders/:orderNumber',
            },
          },
          Profile: {
            screens: {
              Support: 'support',
              DeleteAccount: 'delete-account',
            },
          },
        },
      },
      Location: 'select-location',
    },
  },
};

const navTheme = {
  ...DefaultTheme,
  colors: { ...DefaultTheme.colors, primary: COLORS.brand, background: COLORS.canvas, card: '#fff', text: COLORS.ink, border: COLORS.line },
};

const ICONS = {
  Home: ['home', 'home-outline'],
  Categories: ['grid', 'grid-outline'],
  Cart: ['cart', 'cart-outline'],
  Orders: ['receipt', 'receipt-outline'],
  Profile: ['person', 'person-outline'],
};

function TabIcon({ name, focused, badge }) {
  return (
    <View style={[styles.tabIconWrap, focused && styles.tabIconOn]}>
      <Ionicons name={(ICONS[name] || ['ellipse'])[focused ? 0 : 1]} size={22} color={focused ? COLORS.brand : COLORS.muted} />
      {badge > 0 && <View style={styles.badge}><Text style={styles.badgeText}>{badge > 99 ? '99+' : badge}</Text></View>}
    </View>
  );
}

function screenOpts(title) {
  return { headerStyle: { backgroundColor: '#fff' }, headerTintColor: COLORS.ink, headerTitleStyle: { fontWeight: '700', fontSize: 16 }, title };
}

function HomeStack() {
  return (
    <Stack.Navigator screenOptions={{ headerShown: false }}>
      <Stack.Screen name="HomeMain" component={HomeScreen} />
      <Stack.Screen name="Product" component={ProductScreen} options={screenOpts('Product')} />
      <Stack.Screen name="CategoryProducts" component={CategoryProductsScreen} options={screenOpts('Products')} />
      <Stack.Screen name="Location" component={LocationScreen} options={screenOpts('Delivery location')} />
    </Stack.Navigator>
  );
}
function CategoriesStack() {
  return (
    <Stack.Navigator screenOptions={{ headerShown: false }}>
      <Stack.Screen name="CategoriesMain" component={CategoriesScreen} />
      <Stack.Screen name="CategoryProducts" component={CategoryProductsScreen} options={screenOpts('Products')} />
      <Stack.Screen name="Product" component={ProductScreen} options={screenOpts('Product')} />
    </Stack.Navigator>
  );
}
function CartStack() {
  return (
    <Stack.Navigator screenOptions={{ headerShown: false }}>
      <Stack.Screen name="CartMain" component={CartScreen} />
      <Stack.Screen name="Migration" component={MigrationScreen} options={{ presentation: 'modal', headerShown: true, title: 'Review cart changes', headerStyle: { backgroundColor: '#fff' }, headerTintColor: COLORS.ink }} />
      <Stack.Screen name="Checkout" component={CheckoutScreen} options={screenOpts('Checkout')} />
      <Stack.Screen name="OrderConfirmed" component={OrderConfirmedScreen} options={{ headerShown: false }} />
      <Stack.Screen name="Product" component={ProductScreen} options={screenOpts('Product')} />
    </Stack.Navigator>
  );
}
function OrdersStack() {
  return (
    <Stack.Navigator screenOptions={{ headerShown: false }}>
      <Stack.Screen name="OrdersMain" component={OrdersScreen} />
      <Stack.Screen name="OrderDetail" component={OrderDetailScreen} options={screenOpts('Order details')} />
      <Stack.Screen name="Product" component={ProductScreen} options={screenOpts('Product')} />
    </Stack.Navigator>
  );
}
function ProfileStack() {
  return (
    <Stack.Navigator screenOptions={{ headerShown: false }}>
      <Stack.Screen name="ProfileMain" component={ProfileScreen} />
      <Stack.Screen name="Addresses" component={AddressesScreen} options={screenOpts('Addresses')} />
      <Stack.Screen name="Wishlist" component={WishlistScreen} options={screenOpts('Wishlist')} />
      <Stack.Screen name="Notifications" component={NotificationsScreen} options={screenOpts('Notifications')} />
      <Stack.Screen name="NotificationPrefs" component={NotificationPrefsScreen} options={screenOpts('Notification preferences')} />
      <Stack.Screen name="Support" component={SupportScreen} options={screenOpts('Help & support')} />
      <Stack.Screen name="Suggest" component={SuggestScreen} options={screenOpts('Suggest a product')} />
      <Stack.Screen name="DeleteAccount" component={DeleteAccountScreen} options={screenOpts('Delete account')} />
      <Stack.Screen name="Product" component={ProductScreen} options={screenOpts('Product')} />
      <Stack.Screen name="Login" component={LoginScreen} options={{ headerShown: false }} />
    </Stack.Navigator>
  );
}

function Tabs() {
  const { itemCount } = useCart();
  const insets = useSafeAreaInsets();
  const tabBarHeight = 60 + insets.bottom;
  return (
    <Tab.Navigator
      screenOptions={({ route }) => ({
        headerShown: false,
        tabBarActiveTintColor: COLORS.brand,
        tabBarInactiveTintColor: COLORS.muted,
        tabBarStyle: {
          backgroundColor: '#fff', borderTopColor: 'rgba(20,32,26,0.06)', height: tabBarHeight,
          paddingBottom: 8 + insets.bottom, paddingTop: 6,
          shadowColor: '#14201a', shadowOpacity: 0.06, shadowRadius: 12, shadowOffset: { width: 0, height: -4 }, elevation: 8,
        },
        tabBarLabelStyle: { fontSize: 10, fontWeight: '600' },
        tabBarIcon: ({ focused }) => <TabIcon name={route.name} focused={focused} badge={route.name === 'Cart' ? itemCount : 0} />,
      })}>
      <Tab.Screen name="Home" component={HomeStack} />
      <Tab.Screen name="Categories" component={CategoriesStack} />
      <Tab.Screen name="Cart" component={CartStack} />
      <Tab.Screen name="Orders" component={OrdersStack} />
      <Tab.Screen name="Profile" component={ProfileStack} />
    </Tab.Navigator>
  );
}

function OnboardingScreen() {
  const { completeOnboarding } = useAuth();
  const slides = [
    ['🌾', 'Fresh from local farmers', 'Real produce, picked and packed the same day.'],
    ['🚚', 'Delivery from your nearest outlet', 'We serve HSR Layout, Devarachikkanahalli & Mangammanapalya.'],
    ['📦', 'Track every order', 'Live status from kitchen to your doorstep.'],
  ];
  const [idx, setIdx] = React.useState(0);
  const s = slides[idx];
  return (
    <SafeAreaView style={styles.onboard} edges={['top', 'bottom']}>
      <View style={styles.onboardCard}>
        <Text style={{ fontSize: 64 }}>{s[0]}</Text>
        <Text style={styles.onboardTitle}>{s[1]}</Text>
        <Text style={styles.onboardSub}>{s[2]}</Text>
      </View>
      <View style={{ flexDirection: 'row', gap: 6, marginBottom: 16 }}>
        {slides.map((_, i) => <View key={i} style={[styles.dot, i === idx && { backgroundColor: COLORS.brand, width: 18 }]} />)}
      </View>
      <Pressable style={styles.onboardBtn} onPress={() => (idx < slides.length - 1 ? setIdx(idx + 1) : completeOnboarding())}>
        <Text style={{ color: '#fff', fontWeight: '700', fontSize: 15 }}>{idx < slides.length - 1 ? 'Next' : 'Get started'}</Text>
      </Pressable>
      <Pressable onPress={completeOnboarding} style={{ marginTop: 12 }}>
        <Text style={{ color: COLORS.muted, fontWeight: '600' }}>Skip</Text>
      </Pressable>
    </SafeAreaView>
  );
}

export default function RootNavigator() {
  const { ready, isAuthed, onboarded } = useAuth();
  const [splashDone, setSplashDone] = React.useState(false);
  const conn = useConnectivity();

  const banner = (
    <View style={styles.bannerOverlay} pointerEvents="box-none">
      <ConnectivityBanner online={conn.online} checking={conn.checking} onRetry={conn.recheck} />
    </View>
  );

  if (!ready || !splashDone) {
    return <AnimatedSplashScreen onComplete={() => setSplashDone(true)} />;
  }
  if (!onboarded) {
    return (
      <View style={{ flex: 1 }}>
        <NavigationContainer theme={navTheme} linking={linking}>
          <OnboardingScreen />
        </NavigationContainer>
        {banner}
      </View>
    );
  }

  // Guests browse freely; auth-required surfaces prompt sign-in. Backend enforces auth.
  return (
    <View style={{ flex: 1 }}>
      <NavigationContainer theme={navTheme} linking={linking}>
        <Stack.Navigator screenOptions={{ headerShown: false }}>
          <Stack.Screen name="Main" component={Tabs} />
          <Stack.Screen name="Location" component={LocationScreen} options={screenOpts('Delivery location')} />
          <Stack.Screen name="Login" component={LoginScreen} options={{ presentation: 'modal', headerShown: false }} />
        </Stack.Navigator>
      </NavigationContainer>
      {banner}
    </View>
  );
}

const styles = StyleSheet.create({
  tabIconWrap: { alignItems: 'center', justifyContent: 'center', minWidth: 48, height: 28, borderRadius: 14 },
  tabIconOn: { backgroundColor: COLORS.brandSoft },
  badge: { position: 'absolute', top: -4, right: -10, backgroundColor: COLORS.danger, borderRadius: 8, minWidth: 16, height: 16, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 3 },
  badgeText: { color: '#fff', fontSize: 9, fontWeight: '700' },
  onboard: { flex: 1, backgroundColor: COLORS.brandSoft, alignItems: 'center', justifyContent: 'center', padding: 24 },
  onboardCard: { alignItems: 'center', flex: 1, justifyContent: 'center' },
  onboardTitle: { fontSize: 24, fontWeight: '800', color: COLORS.ink, marginTop: 16, textAlign: 'center' },
  onboardSub: { fontSize: 14, color: COLORS.inkSoft, marginTop: 8, textAlign: 'center' },
  dot: { width: 8, height: 8, borderRadius: 4, backgroundColor: COLORS.line },
  onboardBtn: { backgroundColor: COLORS.brand, borderRadius: 12, paddingVertical: 14, paddingHorizontal: 48, alignSelf: 'stretch', alignItems: 'center' },
  bannerOverlay: { position: 'absolute', top: 0, left: 0, right: 0, zIndex: 100 },
});
