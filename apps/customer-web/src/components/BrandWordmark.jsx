/** Farmers2Customers wordmark with green divider, twin-leaf icon, and italic tagline. */
export default function BrandWordmark({
  brandName = 'Farmers2Customers',
  tagline = 'From Farmers to Your Doorstep',
  compact = false,
  className = '',
}) {
  const isDefault = !brandName || brandName === 'Farmers2Customers';
  return (
    <span className={`inline-flex min-w-0 flex-col items-center leading-none ${className}`}>
      <span
        className={`truncate font-display font-extrabold tracking-tight text-[#104D2C] ${
          compact ? 'text-[13px]' : 'text-[15px] sm:text-[17px]'
        }`}
      >
        {isDefault ? (
          <>
            Farmers<span className="text-[#F59A23]">2</span>Customers
          </>
        ) : (
          brandName
        )}
      </span>
      <span className={`flex w-full items-center gap-1.5 ${compact ? 'my-[2px]' : 'my-[3px]'}`} aria-hidden>
        <span className="h-[1.5px] flex-1 rounded-full bg-[#3C9A1E]" />
        <svg
          className={compact ? 'h-2.5 w-3.5 shrink-0' : 'h-3 w-4 shrink-0'}
          viewBox="0 0 24 16"
          fill="none"
        >
          <path d="M12 14 C12 7 7 3 2 3 C2 9 6 14 12 14 Z" fill="#3C9A1E" />
          <path d="M12 14 C12 6 17 2 22 2 C22 9 18 14 12 14 Z" fill="#228B55" />
        </svg>
        <span className="h-[1.5px] flex-1 rounded-full bg-[#3C9A1E]" />
      </span>
      <span
        className={`truncate italic font-medium tracking-wide text-[#104D2C] ${
          compact ? 'text-[8px]' : 'text-[9.5px] sm:text-[10.5px]'
        }`}
      >
        {tagline}
      </span>
    </span>
  );
}
