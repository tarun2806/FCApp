/** Farmers2Customers wordmark with green divider, twin-leaf icon, and italic tagline. */
export default function BrandWordmark({
  dark = false,
  compact = false,
  subtitle = 'From Farmers to Your Doorstep',
  className = '',
}) {
  const lineColor = dark ? 'bg-[#4ADE80]' : 'bg-[#3C9A1E]';
  const leafPrimary = dark ? '#4ADE80' : '#3C9A1E';
  const leafSecondary = dark ? '#22C55E' : '#228B55';

  return (
    <span className={`inline-flex min-w-0 flex-col items-center leading-none ${className}`}>
      <span
        className={`truncate font-display font-extrabold tracking-tight ${
          dark ? 'text-white' : 'text-[#104D2C]'
        } ${compact ? 'text-[13px]' : 'text-[15px]'}`}
      >
        Farmers<span className="text-[#F59A23]">2</span>Customers
      </span>
      <span className={`flex w-full items-center gap-1.5 ${compact ? 'my-[2px]' : 'my-[3px]'}`} aria-hidden>
        <span className={`h-[1.5px] flex-1 rounded-full ${lineColor}`} />
        <svg
          className={compact ? 'h-2.5 w-3.5 shrink-0' : 'h-3 w-4 shrink-0'}
          viewBox="0 0 24 16"
          fill="none"
        >
          <path d="M12 14 C12 7 7 3 2 3 C2 9 6 14 12 14 Z" fill={leafPrimary} />
          <path d="M12 14 C12 6 17 2 22 2 C22 9 18 14 12 14 Z" fill={leafSecondary} />
        </svg>
        <span className={`h-[1.5px] flex-1 rounded-full ${lineColor}`} />
      </span>
      <span
        className={`truncate italic font-medium tracking-wide ${
          dark ? 'text-emerald-100/80' : 'text-[#104D2C]'
        } ${compact ? 'text-[8px]' : 'text-[9.5px]'}`}
      >
        {subtitle}
      </span>
    </span>
  );
}
