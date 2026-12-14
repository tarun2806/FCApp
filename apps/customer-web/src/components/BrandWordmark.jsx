/** Pure-code Farmers2Customers wordmark with orange arc & leaf above "2", tapered divider, twin leaves, and tagline. */
export default function BrandWordmark({
  brandName = 'Farmers2Customers',
  tagline = 'Fresh from Local Farmers',
  compact = false,
  light = false,
  className = '',
}) {
  const isDefault = !brandName || brandName === 'Farmers2Customers';
  const resolvedTagline =
    !tagline || tagline === 'Fresh from Farmers to Your Home.'
      ? 'Fresh from Local Farmers'
      : tagline;

  return (
    <span className={`inline-flex min-w-0 flex-col items-center leading-none ${compact ? 'pt-1.5' : 'pt-2'} ${className}`}>
      <span
        className={`relative inline-flex items-baseline whitespace-nowrap font-display font-extrabold tracking-tight ${
          light ? 'text-white' : 'text-[#1F3D2B]'
        } ${
          compact ? 'text-[13px]' : 'text-[16px] sm:text-[18px]'
        }`}
      >
        {isDefault ? (
          <>
            <span>Farmers</span>
            <span className="relative inline-block text-[#FF8500]">
              <svg
                className={`pointer-events-none absolute left-1/2 -translate-x-1/2 ${
                  compact ? '-top-[8px] h-[9px] w-[22px]' : '-top-[11px] h-[12px] w-[28px]'
                }`}
                viewBox="0 0 36 16"
                fill="none"
                aria-hidden
              >
                {/* Orange arc over the 2 */}
                <path
                  d="M2 14 C6 5, 16 4, 21 9 C15 7, 8 8, 2 14 Z"
                  fill="#FF8C00"
                />
                {/* Leaf sprouting from top-right of the 2 */}
                <path
                  d="M20 12 C20 5, 25 1, 34 0 C32 7, 27 11, 21 11 Z"
                  fill="#4EA818"
                />
                <path
                  d="M20 13 C23 9, 27 5, 32 2"
                  stroke="#D9F99D"
                  strokeWidth="1"
                  strokeLinecap="round"
                />
              </svg>
              2
            </span>
            <span>Customers</span>
          </>
        ) : (
          <span className="truncate">{brandName}</span>
        )}
      </span>

      {/* Tapered green divider with centered twin leaves */}
      <span className={`flex w-full items-center gap-1.5 ${compact ? 'my-[2px]' : 'my-[3px]'}`} aria-hidden>
        <svg className="h-[3px] flex-1" viewBox="0 0 100 3" preserveAspectRatio="none">
          <path d="M0 1.5 L100 0 L100 3 Z" fill="#4EA818" />
        </svg>
        <svg
          className={compact ? 'h-2.5 w-3.5 shrink-0' : 'h-3 w-4 shrink-0'}
          viewBox="0 0 24 16"
          fill="none"
        >
          <path d="M12 14 C12 7 7 3 2 3 C2 9 6 14 12 14 Z" fill="#4EA818" />
          <path d="M12 14 C12 6 17 2 22 2 C22 9 18 14 12 14 Z" fill="#228B55" />
        </svg>
        <svg className="h-[3px] flex-1" viewBox="0 0 100 3" preserveAspectRatio="none">
          <path d="M0 0 L100 1.5 L0 3 Z" fill="#4EA818" />
        </svg>
      </span>

      <span
        className={`truncate italic font-medium tracking-wide ${
          light ? 'text-sand' : 'text-[#1F3D2B]'
        } ${
          compact ? 'text-[8px]' : 'text-[9.5px] sm:text-[10.5px]'
        }`}
      >
        {resolvedTagline}
      </span>
    </span>
  );
}
