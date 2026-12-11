export const FAQ_CATEGORIES = [
  { id: 'all', label: 'All topics' },
  { id: 'account', label: 'Account & Sign-in' },
  { id: 'location', label: 'Location & Outlets' },
  { id: 'products', label: 'Products & Pricing' },
  { id: 'cart', label: 'Cart & Checkout' },
  { id: 'orders', label: 'Orders & Delivery' },
  { id: 'support', label: 'Support & Refunds' },
];

export const FAQ_ITEMS = [
  // Account & Sign-in
  {
    category: 'account',
    q: 'How do I sign up or sign in?',
    a: 'Enter your 10-digit Indian mobile number and verify with the 6-digit one-time passcode (OTP) sent to you. No password is needed. New users are prompted to enter their full name and optional email right after OTP verification.',
    link: { to: '/login', label: 'Sign in' },
  },
  {
    category: 'account',
    q: 'Can I browse and add items to my cart before signing in?',
    a: 'Yes! Guests can browse products, set a delivery location, and build a cart without signing in. You will only be asked to verify your phone number when proceeding to checkout, and your guest cart automatically merges into your account.',
  },
  {
    category: 'account',
    q: 'How do I update my name or verify my email?',
    a: 'Open Profile → Edit Profile (or Account) to update your full name, email address, and marketing preferences. You can also send a verification link to your email from the Account page.',
    link: { to: '/account', label: 'Account settings' },
  },
  {
    category: 'account',
    q: 'How do I manage notification preferences?',
    a: 'Go to Profile → Notifications or Notification preferences to view alerts and control order, delivery, payment, promotional, and announcement notifications.',
    link: { to: '/profile/notification-preferences', label: 'Notification preferences' },
  },
  {
    category: 'account',
    q: 'How do I delete my account?',
    a: 'Go to Profile → Delete Account and type DELETE to confirm. Order and payment records required by law are retained, while personal profile details are removed.',
    link: { to: '/profile/delete-account', label: 'Delete account' },
  },

  // Location & Outlets
  {
    category: 'location',
    q: 'How does delivery location and outlet matching work?',
    a: 'Enter your area, street, landmark, or pincode on the Location page (or use GPS / drop a pin on the Map or Satellite view). Our system matches your coordinates to the nearest active Farmers2Customers outlet serving your delivery zone.',
    link: { to: '/location', label: 'Set delivery location' },
  },
  {
    category: 'location',
    q: 'Which areas and outlets are currently served?',
    a: 'We operate local Bengaluru outlets — HSR Layout, Devarachikkanahalli, and Mangammanapalya — each serving its surrounding delivery zones and radius.',
    link: { to: '/about', label: 'About our outlets' },
  },
  {
    category: 'location',
    q: 'What happens if I change my delivery location while I have items in my cart?',
    a: 'Each cart is linked to a specific outlet. If your new address is served by a different outlet, you will see an outlet-mismatch notice and can review or migrate your cart items to the new outlet before checkout.',
    link: { to: '/cart', label: 'View cart' },
  },
  {
    category: 'location',
    q: 'Why does an outlet show as temporarily offline or unavailable?',
    a: 'Outlets can pause orders temporarily during restocking, high load, or outside operating hours. You can still browse and keep items in your cart, and checkout resumes as soon as the outlet reopens.',
  },
  {
    category: 'location',
    q: 'How do I save or manage multiple delivery addresses?',
    a: 'Go to Profile → Saved Addresses to add home, work, or other addresses using search and the map pin picker, edit existing addresses, delete old ones, or set a default address.',
    link: { to: '/profile/addresses', label: 'Saved addresses' },
  },

  // Products & Pricing
  {
    category: 'products',
    q: 'Why do prices and availability differ between areas?',
    a: 'Each outlet manages its own fresh inventory and local pricing. The price, pack variants, and stock status shown always reflect the outlet serving your selected delivery address.',
  },
  {
    category: 'products',
    q: 'What product categories are available?',
    a: 'We stock fresh Fruits, Vegetables, Leafy Vegetables, Flowers, Sprouts & microgreens, and Masala & everyday essentials.',
    link: { to: '/categories', label: 'Browse categories' },
  },
  {
    category: 'products',
    q: 'What do "Low stock" and "Out of stock" badges mean?',
    a: 'We show live outlet stock rather than silently substituting items. "Low stock" warns when only a few units remain; "Out of stock" prevents adding unavailable items until the outlet restocks.',
  },
  {
    category: 'products',
    q: 'How does the wishlist work?',
    a: 'Tap the heart icon on any product card or detail page to save it to your Wishlist. Wishlist prices and stock automatically reflect your currently selected outlet.',
    link: { to: '/wishlist', label: 'Open wishlist' },
  },
  {
    category: 'products',
    q: 'Can I request a product that is not in the catalogue?',
    a: 'Yes! Go to Profile → Suggest a product and tell us what you are looking for. Our merchandising team reviews every suggestion.',
    link: { to: '/profile/suggest-products', label: 'Suggest a product' },
  },

  // Cart & Checkout
  {
    category: 'cart',
    q: 'How do I qualify for free delivery?',
    a: 'Your cart shows a live free-delivery progress bar based on your outlet’s free-delivery threshold (₹499 by default). Once your items subtotal reaches the threshold, delivery is free.',
  },
  {
    category: 'cart',
    q: 'How do I apply a coupon or promo code?',
    a: 'Open the full Cart page (or Checkout) and enter your coupon code in the Order Summary box. Valid discounts are calculated immediately against your outlet and subtotal.',
    link: { to: '/cart', label: 'Go to cart' },
  },
  {
    category: 'cart',
    q: 'What happens if my internet drops while updating the cart?',
    a: 'Quantity changes made offline are queued locally and flagged as Pending. When your connection returns, they sync automatically and stock/prices are re-verified before checkout.',
  },
  {
    category: 'cart',
    q: 'What payment methods are supported at checkout?',
    a: 'You can pay via Cash on Delivery (COD) or online payment via Razorpay (UPI, cards, netbanking, wallets) where enabled for your outlet.',
  },

  // Orders & Delivery
  {
    category: 'orders',
    q: 'How do I track my order status?',
    a: 'Open Profile → My Orders and select an order to view its live progress timeline (Placed → Confirmed → Picking → Packed → Ready for Dispatch → Out for Delivery → Delivered) along with status timestamps.',
    link: { to: '/orders', label: 'My orders' },
  },
  {
    category: 'orders',
    q: 'Can I reorder a past basket in one click?',
    a: 'Yes! On My Orders (or on an Order Detail page), click Reorder on any delivered, cancelled, or failed order to add its available items straight back into your cart.',
    link: { to: '/orders', label: 'Reorder from past orders' },
  },
  {
    category: 'orders',
    q: 'How do I cancel an order?',
    a: 'Open the order in My Orders and click Cancel order if it is still in a cancelable stage (before packing/dispatch completes). See our Cancellation Policy for full details.',
    link: { to: '/cancellation-policy', label: 'Cancellation policy' },
  },
  {
    category: 'orders',
    q: 'How do I share delivery feedback?',
    a: 'After delivery, you receive a secure feedback link where you can rate your delivery experience and leave comments for our operations team.',
  },

  // Support & Refunds
  {
    category: 'support',
    q: 'How do I contact customer support or chat with the team?',
    a: 'Open Help & Support from your profile or footer, pick a quick topic or click "+ Raise ticket", link an order if relevant, and attach a photo if needed. Once created, you can chat live with our support team in the same thread, or view our Contact page.',
    link: { to: '/support', label: 'Open Help & Support' },
  },
  {
    category: 'support',
    q: 'Can I reopen a support ticket if my issue is not resolved?',
    a: 'Yes. On any ticket marked Resolved, open the conversation and click "Reopen ticket" to notify our support team and continue the chat.',
    link: { to: '/support', label: 'View my tickets' },
  },
  {
    category: 'support',
    q: 'How do refunds work for missing, wrong, or damaged items?',
    a: 'Raise a support ticket under Missing item, Wrong product, or Damaged product with your order number and an optional photo. Approved refunds are processed back to your original payment method (or via the agreed method for COD orders).',
    link: { to: '/refund-policy', label: 'Refund policy' },
  },
];
