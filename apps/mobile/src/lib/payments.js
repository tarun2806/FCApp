import { api } from './api';

export async function verifyRazorpayPayment(payment, sdkResponse) {
  return api('/payments/razorpay/verify', {
    method: 'POST',
    body: {
      razorpayOrderId: sdkResponse.razorpay_order_id || payment.razorpayOrderId,
      razorpayPaymentId: sdkResponse.razorpay_payment_id,
      razorpaySignature: sdkResponse.razorpay_signature,
    },
  });
}
