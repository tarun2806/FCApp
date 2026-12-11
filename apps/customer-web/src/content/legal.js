// Centralized legal & policy content. ALL documents are DRAFT — see
// docs/legal-review.md for approval status. Anything in [BRACKETS] is an
// unconfirmed business detail that MUST be filled before publication.

export const LEGAL_STATUS = 'DRAFT — BUSINESS REVIEW REQUIRED';
export const LAST_UPDATED = '30 November 2026';

export const SUPPORT_EMAIL = '[support email — confirm]';
export const SUPPORT_PHONE = '[support phone — confirm]';
const REGISTERED_ADDRESS = '[registered business address — confirm]';

export const POLICIES = {
  privacy: {
    title: 'Privacy Policy',
    sections: [
      ['Introduction', `This Privacy Policy explains how Farmers2Customers ("we", "us") collects, uses and protects your personal data when you use our website, mobile applications and services (collectively, the "Services"). It is published in accordance with the Digital Personal Data Protection Act, 2023 (DPDP Act) and rules in force at the time of publication. ${LEGAL_STATUS}.`],
      ['Information we collect', `We collect: (a) account information — your name, phone number and/or email address used for sign-in; (b) delivery addresses you save, including optional GPS coordinates; (c) order, payment-status and transaction records; (d) wishlist and browsing activity within the Services; (e) support tickets and product suggestions you submit; (f) notification preferences you set; (g) device and technical data needed to operate and secure the Services.`],
      ['How we use your information', `We use your data to: create and secure your account; verify delivery serviceability and assign the correct outlet; process and deliver orders; process payments through our payment provider; send essential order, delivery, payment and security messages; respond to support requests; review product suggestions; and — only with your consent — send promotional communications. Essential transactional messages cannot be disabled; marketing preferences are controlled separately in Notification preferences.`],
      ['Location information', `Delivery location may be determined from the address or pincode you enter, or from GPS coordinates if you choose to share them. Location is used only to determine which of our outlets can serve you and to fulfil deliveries.`],
      ['Payment information', `Card and other payment credentials are handled by our payment provider (Razorpay). We do not store raw card numbers or CVV. We receive only payment status and references needed to fulfil and reconcile orders.`],
      ['Sharing', `We share data only as needed: with delivery partners to complete deliveries; with our payment provider to process payments; and with service providers who operate the Services under contract. We do not sell your personal data.`],
      ['Storage and security', `Data is stored on secured servers with access controls, encryption in transit and audit logging for sensitive operations. No system is perfectly secure; we apply reasonable safeguards appropriate to the data.`],
      ['Retention', `We retain account and order data while your account is active and as required for legal, tax and financial record-keeping after closure. You may request deletion of your account; legally required records are retained in anonymized or minimized form.`],
      ['Your rights', `Under applicable law you may request access to, correction of, or deletion of your personal data, withdraw consent, and nominate a person to exercise these rights. Use the in-app account deletion or contact us at ${SUPPORT_EMAIL}.`],
      ['Cookies', `The website uses browser storage for sign-in sessions, cart and preferences. We do not use third-party advertising trackers.`],
      ['Changes', `We may update this policy; material changes will be notified through the Services or by email. Continued use after the effective date constitutes acceptance.`],
      ['Contact', `Privacy requests: ${SUPPORT_EMAIL} · ${SUPPORT_PHONE} · ${REGISTERED_ADDRESS}`],
    ],
  },
  terms: {
    title: 'Terms & Conditions',
    sections: [
      ['Acceptance', `By using Farmers2Customers you agree to these terms. If you do not agree, do not use the Services.`],
      ['Your account', `You must provide accurate registration details, keep OTP-based sign-in secure, and are responsible for activity under your account. You may delete your account from Profile → Delete Account; legally required records are retained.`],
      ['Products & pricing', `Our catalogue is managed centrally, but prices, availability and stock are specific to each outlet. Prices and availability shown at checkout are validated by our servers and are authoritative.`],
      ['Orders', `Each order is fulfilled by exactly one outlet chosen by our delivery-serviceability rules. Orders are not split across outlets. An order is confirmed only when our backend confirms it; payment callbacks alone do not confirm payment.`],
      ['Payment', `We support online payment (via Razorpay) and Cash on Delivery where offered. Online payments are verified server-side; COD is collected on delivery.`],
      ['Delivery', `Delivery coverage is determined per outlet (approximately 5 km) and validated against your address. Delivery is performed by third-party partners; estimated times are indicative, not guaranteed.`],
      ['Cancellation & refunds', `Cancellation and refund eligibility depend on order stage and are governed by our Cancellation and Refund Policies. Do not assume an order can be cancelled once the outlet has begun processing.`],
      ['Acceptable use', `You agree not to misuse the Services, submit false information, attempt to bypass security or pricing, or interfere with other customers' orders.`],
      ['Intellectual property', `The Farmers2Customers name, logo, design and content are our property. Product images and descriptions are provided for shopping purposes.`],
      ['Liability', `To the extent permitted by law, we are not liable for indirect or consequential losses, or for delays caused by delivery partners, payment providers or circumstances beyond our control. Nothing in these terms limits liability that cannot be excluded under applicable law.`],
      ['Governing law', `These terms are governed by the laws of India. Disputes are subject to the jurisdiction of the courts of Bengaluru, Karnataka, unless applicable consumer-protection law provides otherwise.`],
      ['Changes', `We may revise these terms; continued use after notice constitutes acceptance. Material changes will be communicated through the Services.`],
      ['Contact', `Questions about these terms: ${SUPPORT_EMAIL} · ${SUPPORT_PHONE}`],
    ],
  },
  delivery: {
    title: 'Delivery Policy',
    sections: [
      ['Coverage', `We operate three outlets in Bengaluru — HSR Layout, Devarachikkanahalli and Mangammanapalya — each covering roughly a 5 km radius. Actual serviceability is determined by our system against your delivery address or pincode.`],
      ['Outlet assignment', `Your order is assigned to the outlet that serves your location. If you change your delivery address, the outlet may change; when your cart contains items from another outlet we show an explicit migration preview before anything changes. We never silently switch outlets.`],
      ['Delivery partners', `Deliveries are fulfilled by third-party delivery partners. Delivery charges and any minimum-order requirements shown at checkout come from authoritative backend configuration.`],
      ['Availability', `Products may be out of stock at your outlet. Prices, stock and availability are outlet-specific and revalidated when you check out.`],
      ['Timing', `Estimated delivery times are indicative only and may vary with order volume, weather or partner availability. We do not guarantee fixed delivery slots unless explicitly confirmed at checkout.`],
      ['Failed deliveries', `If you are unavailable at the delivery address or the address cannot be reached, the order may be returned or cancelled and any applicable refund processed per our Refund Policy. Keep your contact details current.`],
      ['Address issues', `Please double-check your address, landmark and contact number. Incorrect addresses may delay or prevent delivery.`],
      ['Complaints', `Delivery issues can be raised via Help & Support with your order number.`],
    ],
  },
  cancellation: {
    title: 'Cancellation Policy',
    sections: [
      ['Before processing', `You may cancel an order from your order details while the outlet has not yet begun processing it. Cancellation availability is shown in the app based on the order\'s actual status.`],
      ['After processing begins', `Once the outlet has started preparing or packing your order, cancellation may no longer be available. Any items already prepared may be non-returnable.`],
      ['After dispatch', `Orders that have been dispatched cannot be cancelled through the app. Contact support immediately if there is a delivery problem.`],
      ['COD orders', `Cash-on-delivery orders can be cancelled before dispatch under the same rules. No payment refund is needed; any advance amount is refunded per the Refund Policy.`],
      ['Online-paid orders', `For prepaid orders, cancellation triggers a refund to the original payment method through our payment provider. Refund timing depends on the provider and your bank.`],
      ['Failed or pending payments', `If payment fails or remains pending, the order is not confirmed. Do not retry payment repeatedly; contact support if an amount was debited.`],
      ['Exceptions', `We may be unable to cancel orders involving perishable items already prepared, or where cancellation would violate payment-provider rules.`],
      ['How to cancel', `Open Orders → select the order → Cancel, where the option is available. You will see the result immediately; status history is recorded.`],
    ],
  },
  refund: {
    title: 'Refund Policy',
    sections: [
      ['Eligibility', `Refunds may apply for: orders cancelled before dispatch; items reported missing, damaged or of unacceptable quality; failed or duplicate payments; and delivery failures attributable to us.`],
      ['How to request', `Raise a refund request via Help & Support with your order number and a description (and photos where relevant). Our team reviews each request against the order record.`],
      ['Verification', `Refund eligibility is verified against authoritative order, payment and inventory records — not customer claims alone. Approved refunds are processed to the original payment method where applicable.`],
      ['COD orders', `For cash-on-delivery orders, any approved refund is returned via the payment method you provide or account credit, as communicated during resolution.`],
      ['Timing', `[Refund processing timeline — business to confirm, e.g. "X business days after approval"]`],
      ['Failed payments', `If money was debited for a payment that failed or was never confirmed, contact support with the transaction reference. Duplicate or erroneous captures are reversed through the payment provider.`],
      ['Non-refundable scenarios', `Products consumed or damaged after delivery by the customer, and orders cancelled after the outlet has completed packing, may not be refundable except where required by law.`],
      ['Escalation', `If a refund is declined and you disagree, reply on the same support ticket for review.`],
    ],
  },
};

export const FAQ = [
  ['How do I sign up?', 'Use your phone number or email — we send a one-time passcode (OTP) to verify you. No password needed.'],
  ['How does delivery location work?', 'Enter your pincode or full address on the Location page. Our system checks which outlet serves you. You can also share GPS location optionally.'],
  ['Why do prices differ between areas?', 'Each outlet manages its own prices and stock. The price shown is always for the outlet serving your address.'],
  ['How do I place an order?', 'Browse or search products, add items to cart, choose a saved address at checkout, review the server-calculated totals, and pay online or by Cash on Delivery.'],
  ['What payment methods are supported?', 'Online payment via Razorpay and Cash on Delivery where enabled for your outlet.'],
  ['How do I track my order?', 'Open Orders from your profile to see status history and delivery details for each order.'],
  ['How do I cancel an order?', 'If your order hasn\'t started processing, open the order and use Cancel. Availability depends on the order stage — see our Cancellation Policy.'],
  ['How do refunds work?', 'Raise a request via Help & Support with your order number. Eligible refunds are verified and processed per our Refund Policy.'],
  ['How does the wishlist work?', 'Tap the heart on any product to save it. Wishlist prices and availability reflect your current outlet.'],
  ['How do I manage addresses?', 'Profile → Saved Addresses lets you add, edit, delete and set a default delivery address.'],
  ['How do I suggest a product?', 'Profile → Suggest a product. Our team reviews every suggestion before anything is added to the catalogue.'],
  ['How do I change notifications?', 'Profile → Notification preferences lets you control order, delivery, payment, promotional and announcement messages.'],
  ['How do I delete my account?', 'Profile → Delete Account. You must type DELETE to confirm; order and payment records required by law are retained.'],
  ['How do I contact support?', 'Use Help & Support in your profile to raise a ticket, or reach us at ' + SUPPORT_EMAIL + ' / ' + SUPPORT_PHONE + '.'],
];

export const ABOUT = {
  title: 'About Farmers2Customers',
  paragraphs: [
    'Farmers2Customers brings fresh farm produce and groceries from local Bengaluru outlets directly to your doorstep.',
    'We operate three outlets — HSR Layout, Devarachikkanahalli and Mangammanapalya — each serving customers within roughly a 5 km radius. Every order is fulfilled by the outlet closest to your delivery address, with prices and stock managed per outlet.',
    'Our catalogue spans fresh fruits and vegetables, flowers, sprouts and microgreens, and masala items. We believe in transparent, outlet-specific pricing and honest availability — if an item is out of stock, we say so rather than substitute silently.',
    'Ordering is simple: pick your location, browse the catalogue, add to cart, and choose online payment or Cash on Delivery. Track your order and get help anytime from your account.',
  ],
};

export const CONTACT = {
  title: 'Contact Us',
  lines: [
    `Email: ${SUPPORT_EMAIL}`,
    `Phone / WhatsApp: ${SUPPORT_PHONE}`,
    `Registered address: ${REGISTERED_ADDRESS}`,
    'Outlets: HSR Layout · Devarachikkanahalli · Mangammanapalya, Bengaluru',
  ],
  note: 'For order issues, the fastest route is Help & Support inside your account — include your order number.',
};
