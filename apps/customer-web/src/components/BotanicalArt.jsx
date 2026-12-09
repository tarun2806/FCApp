/**
 * Category-mapped botanical SVG illustrations used when a product has no
 * photo (or the photo fails to load). Pure inline SVG — no network assets.
 */

const PALETTES = {
  fruit: { bg1: '#fdeee0', bg2: '#fbd9c4', ink: '#b4552d', leaf: '#2f7a4d' },
  vegetable: { bg1: '#e9f6e4', bg2: '#d3ecd0', ink: '#3d7a3a', leaf: '#2f7a4d' },
  leafy: { bg1: '#e6f4e9', bg2: '#cde9d4', ink: '#2f7a4d', leaf: '#1f5c37' },
  flower: { bg1: '#fbeaf0', bg2: '#f6d3e0', ink: '#b04a7a', leaf: '#3d7a3a' },
  sprout: { bg1: '#eef7e6', bg2: '#d8ecc4', ink: '#5b8f3c', leaf: '#3d7a3a' },
  dairy: { bg1: '#eef3fb', bg2: '#dbe7f7', ink: '#3d5a9e', leaf: '#6b8f5a' },
  default: { bg1: '#e9f4ec', bg2: '#d2e8da', ink: '#2f7a4d', leaf: '#3d7a3a' },
};

const FRUIT_WORDS = /apple|orange|banana|mango|papaya|guava|pomegranate|grape|watermelon|muskmelon|melon|lemon|lime|sweet lime|mosambi|chikoo|sapota|jack ?fruit|pineapple|strawberr|blueberr|pear|peach|plum|cherry|fruit|amla|ber|sitaphal|custard|dates?|dry fruit|nuts?|almond|cashew/i;
const LEAFY_WORDS = /spinach|coriander|cilantro|mint|basil|curry ?leaf|curry ?patta|fenugreek|methi|lettuce|cabbage|bok ?choy|kale|microgreen|greens|palak|dill|lemon grass|lemongrass|parsley|sage|thyme|rosemary|salad|leafy/i;
const FLOWER_WORDS = /flower|rose|jasmine|marigold|hibiscus|lotus|dahlia|tulip|sunflower|bouquet|flora|chameli|mallige|poppy|orchid|lily|gerbera|daisy/i;
const SPROUT_WORDS = /sprout|micro ?green|seedling|wheatgrass|barley|broccoli sprout|alfalfa|bean sprout|moong|chana sprout/i;
const DAIRY_WORDS = /milk|curd|yogurt|dahi|butter|ghee|cheese|paneer|cream|lassi|buttermilk|khoa|makkhan|malai/i;
const VEGETABLE_WORDS = /tomato|onion|potato|carrot|brinjal|eggplant|lady ?finger|bhindi|beans?|pea|capsicum|pepper|cucumber|cauliflower|broccoli|cabbage|beetroot|radish|turnip|drumstick|ginger|garlic|chilli|mirchi|pumpkin|ash ?gourd|bottle ?gourd|bitter ?gourd|bottle|ridge ?gourd|turai|lauki|parwal|tinda|ivy ?gourd|karela|koora|coriander? stem|vegetable|sabzi|lau|methi|celery|zucchini|courgette|avocado|corn|maize|mushroom|raw banana|plantain|arbi|colocasia|yam|sweet potato|ratalu|jimikand|kacche|raw/i;

/** Resolve a botanical category key from a product/category slug, name, or slug+name. */
export function categoryKeyFor(...texts) {
  const s = texts.filter(Boolean).join(' ');
  if (!s.trim()) return 'default';
  if (FLOWER_WORDS.test(s)) return 'flower';
  if (SPROUT_WORDS.test(s)) return 'sprout';
  if (DAIRY_WORDS.test(s)) return 'dairy';
  if (LEAFY_WORDS.test(s)) return 'leafy';
  if (FRUIT_WORDS.test(s)) return 'fruit';
  if (VEGETABLE_WORDS.test(s)) return 'vegetable';
  return 'default';
}

function Scene({ kind, className = '' }) {
  const p = PALETTES[kind] || PALETTES.default;
  const gid = `bot-${kind}`;
  return (
    <svg viewBox="0 0 200 200" className={className} role="img" aria-label={`${kind} illustration`}>
      <defs>
        <radialGradient id={gid} cx="50%" cy="38%" r="75%">
          <stop offset="0%" stopColor={p.bg1} />
          <stop offset="100%" stopColor={p.bg2} />
        </radialGradient>
      </defs>
      <rect width="200" height="200" fill={`url(#${gid})`} />
      {kind === 'fruit' && (
        <g>
          <circle cx="100" cy="112" r="52" fill={p.ink} opacity="0.92" />
          <circle cx="84" cy="96" r="14" fill="#ffffff" opacity="0.18" />
          <path d="M100 62 q4 -14 16 -18" stroke={p.leaf} strokeWidth="5" fill="none" strokeLinecap="round" />
          <path d="M104 66 q22 -8 30 8 q-22 8 -30 -8z" fill={p.leaf} />
          <circle cx="140" cy="140" r="20" fill={p.ink} opacity="0.55" />
          <circle cx="58" cy="148" r="12" fill={p.ink} opacity="0.4" />
        </g>
      )}
      {kind === 'vegetable' && (
        <g>
          <path d="M100 60 q-30 10 -34 44 q-4 40 34 62 q38 -22 34 -62 q-4 -34 -34 -44z" fill={p.ink} opacity="0.9" />
          <path d="M88 66 q-8 -22 6 -34 M104 66 q10 -20 26 -24" stroke={p.leaf} strokeWidth="6" fill="none" strokeLinecap="round" />
          <path d="M78 108 q22 10 44 0 M76 128 q24 12 48 0" stroke="#ffffff" strokeWidth="4" fill="none" opacity="0.35" strokeLinecap="round" />
          <circle cx="146" cy="70" r="14" fill={p.ink} opacity="0.45" />
        </g>
      )}
      {kind === 'leafy' && (
        <g>
          <path d="M100 170 C 60 140 52 96 66 60 C 84 96 92 130 100 170z" fill={p.ink} opacity="0.9" />
          <path d="M100 170 C 140 140 148 96 134 60 C 116 96 108 130 100 170z" fill={p.ink} opacity="0.75" />
          <path d="M100 170 C 84 150 80 118 86 88 C 96 118 100 146 100 170z" fill="#ffffff" opacity="0.22" />
          <path d="M100 178 q0 -30 0 -46" stroke={p.leaf} strokeWidth="6" strokeLinecap="round" />
          <circle cx="60" cy="52" r="10" fill={p.ink} opacity="0.4" />
          <circle cx="146" cy="140" r="8" fill={p.ink} opacity="0.35" />
        </g>
      )}
      {kind === 'flower' && (
        <g>
          {[0, 60, 120, 180, 240, 300].map((a) => (
            <ellipse key={a} cx="100" cy="78" rx="17" ry="30" fill={p.ink} opacity="0.85"
              transform={`rotate(${a} 100 108)`} />
          ))}
          <circle cx="100" cy="108" r="17" fill="#f6c945" />
          <circle cx="100" cy="108" r="9" fill="#e8a33d" />
          <path d="M100 128 q-4 30 -18 44 M100 128 q4 30 18 44 M100 128 v48" stroke={p.leaf} strokeWidth="6" fill="none" strokeLinecap="round" />
          <path d="M92 158 q-14 -4 -20 -16 q16 -2 22 10z" fill={p.leaf} />
          <path d="M108 166 q14 -2 20 -14 q-16 -4 -22 8z" fill={p.leaf} />
        </g>
      )}
      {kind === 'sprout' && (
        <g>
          <path d="M60 150 h80 l-8 30 a10 10 0 0 1 -10 8 h-44 a10 10 0 0 1 -10 -8z" fill={p.ink} opacity="0.85" />
          <path d="M60 150 h80 l-2 8 h-76z" fill="#ffffff" opacity="0.2" />
          <path d="M100 150 C 100 118 96 96 84 78" stroke={p.leaf} strokeWidth="6" fill="none" strokeLinecap="round" />
          <path d="M100 150 C 100 118 104 96 116 78" stroke={p.leaf} strokeWidth="6" fill="none" strokeLinecap="round" />
          <path d="M84 80 q-22 -6 -30 12 q20 8 30 -12z" fill={p.ink} opacity="0.85" />
          <path d="M116 80 q22 -6 30 12 q-20 8 -30 -12z" fill={p.ink} opacity="0.85" />
          <path d="M100 150 C 100 128 100 110 100 96" stroke={p.ink} strokeWidth="5" fill="none" strokeLinecap="round" opacity="0.6" />
          <circle cx="146" cy="60" r="9" fill={p.ink} opacity="0.35" />
          <circle cx="52" cy="66" r="6" fill={p.ink} opacity="0.3" />
        </g>
      )}
      {kind === 'dairy' && (
        <g>
          <path d="M78 84 h44 v10 l10 14 v66 a8 8 0 0 1 -8 8 h-48 a8 8 0 0 1 -8 -8 v-66 l10 -14z" fill={p.ink} opacity="0.9" />
          <path d="M78 84 h44 v8 h-44z" fill={p.leaf} opacity="0.9" />
          <path d="M84 116 h32 v44 h-32z" fill="#ffffff" opacity="0.28" rx="4" />
          <path d="M70 60 q30 -14 60 0" stroke={p.ink} strokeWidth="6" fill="none" strokeLinecap="round" opacity="0.5" />
          <circle cx="146" cy="140" r="14" fill={p.ink} opacity="0.35" />
        </g>
      )}
      {kind === 'default' && (
        <g>
          <path d="M100 168 C 66 148 58 110 70 76 C 84 106 92 138 100 168z" fill={p.ink} opacity="0.9" />
          <path d="M100 168 C 134 148 142 110 130 76 C 116 106 108 138 100 168z" fill={p.ink} opacity="0.7" />
          <path d="M100 168 q-2 -34 0 -52" stroke={p.leaf} strokeWidth="5" strokeLinecap="round" />
          <circle cx="62" cy="60" r="9" fill={p.ink} opacity="0.35" />
          <circle cx="142" cy="132" r="7" fill={p.ink} opacity="0.3" />
        </g>
      )}
    </svg>
  );
}

/**
 * Decorative "farm fresh" scene for the home hero — layered botanical SVG
 * with soft gradient, produce silhouettes and leaf sprigs. No photo assets.
 */
export function HarvestScene({ className = '' }) {
  return (
    <svg viewBox="0 0 520 420" className={className} role="img" aria-label="Illustration of fresh farm produce">
      <defs>
        <linearGradient id="hs-bg" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#e9f6e7" />
          <stop offset="55%" stopColor="#d8ecd2" />
          <stop offset="100%" stopColor="#c9e4d2" />
        </linearGradient>
        <radialGradient id="hs-glow" cx="50%" cy="30%" r="60%">
          <stop offset="0%" stopColor="#ffffff" stopOpacity="0.85" />
          <stop offset="100%" stopColor="#ffffff" stopOpacity="0" />
        </radialGradient>
      </defs>
      <rect width="520" height="420" rx="24" fill="url(#hs-bg)" />
      <rect width="520" height="420" rx="24" fill="url(#hs-glow)" />
      {/* sun */}
      <circle cx="410" cy="86" r="44" fill="#f6c945" opacity="0.9" />
      <circle cx="410" cy="86" r="58" fill="#f6c945" opacity="0.18" />
      {/* distant hills */}
      <path d="M0 300 Q 130 240 260 290 T 520 280 V420 H0 Z" fill="#b7d9b4" opacity="0.55" />
      <path d="M0 330 Q 160 290 320 325 T 520 315 V420 H0 Z" fill="#9ecb9b" opacity="0.5" />
      {/* tomato */}
      <g transform="translate(120 250)">
        <circle r="52" fill="#d9534f" />
        <circle cx="-16" cy="-14" r="14" fill="#ffffff" opacity="0.22" />
        <path d="M0 -46 q-14 -16 -30 -12 q14 4 18 14 q-16 -8 -28 2 q12 2 20 10 q-10 -2 -16 6 q10 0 18 6 q6 -12 16 -16z" fill="#2f7a4d" />
        <path d="M0 -44 v-14" stroke="#2f7a4d" strokeWidth="6" strokeLinecap="round" />
      </g>
      {/* carrot */}
      <g transform="translate(300 268) rotate(-14)">
        <path d="M0 -58 q26 30 20 96 q-2 22 -12 30 q-14 -8 -14 -34 q0 -60 6 -92z" fill="#e8873a" />
        <path d="M4 -30 h10 M2 0 h10 M2 28 h8" stroke="#c96a24" strokeWidth="4" strokeLinecap="round" />
        <path d="M4 -58 q-18 -18 -34 -14 M8 -60 q4 -22 18 -26 M4 -56 q-6 -20 -20 -22" stroke="#3d7a3a" strokeWidth="6" fill="none" strokeLinecap="round" />
      </g>
      {/* leafy bunch */}
      <g transform="translate(430 240)">
        <path d="M0 60 C -30 30 -34 -8 -20 -44 C -4 -8 2 28 0 60z" fill="#2f7a4d" />
        <path d="M0 60 C 30 30 34 -8 20 -44 C 4 -8 -2 28 0 60z" fill="#3d8a58" />
        <path d="M0 60 C -8 36 -8 8 0 -20 C 8 8 8 36 0 60z" fill="#57a06c" />
      </g>
      {/* wheat sprig */}
      <g transform="translate(70 120)">
        <path d="M0 120 q4 -60 -6 -110" stroke="#b98a3e" strokeWidth="5" fill="none" strokeLinecap="round" />
        {[0, 1, 2, 3].map((i) => (
          <ellipse key={i} cx={i % 2 ? 10 : -10} cy={96 - i * 24} rx="9" ry="16" fill="#d9b25f" transform={`rotate(${i % 2 ? 30 : -30} ${i % 2 ? 10 : -10} ${96 - i * 24})`} />
        ))}
      </g>
      {/* basket */}
      <g transform="translate(255 322)">
        <path d="M-58 0 h116 l-12 62 a12 12 0 0 1 -12 10 h-68 a12 12 0 0 1 -12 -10z" fill="#a9743f" />
        <path d="M-58 0 h116 l-3 16 h-110z" fill="#8f5f30" />
        <path d="M-46 34 h92 M-50 52 h100" stroke="#8f5f30" strokeWidth="5" />
        <circle cx="-20" cy="-14" r="16" fill="#d9534f" />
        <circle cx="8" cy="-20" r="14" fill="#e8873a" />
        <path d="M-30 -34 q10 -12 22 -8 M0 -38 q8 -10 20 -6" stroke="#3d7a3a" strokeWidth="5" fill="none" strokeLinecap="round" />
      </g>
      {/* floating leaves */}
      <path d="M70 60 q30 -18 52 -4 q-24 20 -52 4z" fill="#3d8a58" opacity="0.7" />
      <path d="M470 180 q26 -14 44 -2 q-20 18 -44 2z" fill="#57a06c" opacity="0.7" />
      <circle cx="180" cy="80" r="7" fill="#f6c945" opacity="0.8" />
      <circle cx="250" cy="50" r="5" fill="#f6c945" opacity="0.6" />
    </svg>
  );
}

/** Fallback visual for a product card / detail page. Accepts product-ish fields. */
export default function CategoryFallbackIllustration({ product, categorySlug, categoryName, className = '' }) {
  const key = categoryKeyFor(
    categorySlug, categoryName,
    product?.categorySlug, product?.categoryName,
    product?.slug, product?.name,
  );
  return <Scene kind={key} className={className} />;
}
