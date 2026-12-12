/** F2C brand mark used in admin sidebar, mobile drawer, and login screen. */
export default function BrandMark({ className = 'h-10 w-12' }) {
  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center overflow-hidden rounded-lg bg-white ${className}`}
      aria-hidden
    >
      <img
        src="/brand/logo.png"
        alt=""
        className="h-full w-full object-contain"
        decoding="async"
      />
    </span>
  );
}
