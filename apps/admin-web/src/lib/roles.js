/**
 * Cosmetic role gating for navigation only — the backend enforces
 * ROLE_PERMISSION_MATRIX.md on every request.
 */

const ALL = ['SUPER_ADMIN', 'BUSINESS_OWNER'];

// roles that may see an item (any-match). 'staff' = any non-customer staff role.
export const NAV = [
  {
    group: 'Overview',
    items: [
      { to: '/', label: 'Dashboard', end: true, roles: 'staff' },
    ],
  },
  {
    group: 'Sales',
    items: [
      { to: '/reports', label: 'Reports & analytics', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF', 'ORDER_STAFF', 'FINANCE_STAFF'] },
      { to: '/outlets/compare', label: 'Outlet comparison', roles: ALL },
    ],
  },
  {
    group: 'Catalogue',
    items: [
      { to: '/products', label: 'Products', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF'] },
      { to: '/categories', label: 'Categories', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF'] },
      { to: '/imports', label: 'Bulk import', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF'] },
    ],
  },
  {
    group: 'Inventory',
    items: [
      { to: '/inventory', label: 'Stock levels', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF', 'ORDER_STAFF'] },
      { to: '/availability', label: 'Outlet availability', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF'] },
    ],
  },
  {
    group: 'Orders',
    items: [
      { to: '/orders', label: 'Order queue', roles: [...ALL, 'OUTLET_MANAGER', 'INVENTORY_STAFF', 'ORDER_STAFF', 'SUPPORT_STAFF'] },
    ],
  },
  {
    group: 'Delivery',
    items: [
      { to: '/delivery', label: 'Providers', roles: [...ALL, 'OUTLET_MANAGER'] },
    ],
  },
  {
    group: 'Payments',
    items: [
      { to: '/payments', label: 'Payments & refunds', roles: [...ALL, 'FINANCE_STAFF'] },
      { to: '/coupons', label: 'Coupons', roles: ALL },
    ],
  },
  {
    group: 'Customers',
    items: [
      { to: '/support', label: 'Support tickets', roles: [...ALL, 'OUTLET_MANAGER', 'SUPPORT_STAFF'] },
      { to: '/suggestions', label: 'Product suggestions', roles: 'staff' },
    ],
  },
  {
    group: 'Team',
    items: [
      { to: '/staff', label: 'Staff & permissions', roles: ALL },
      { to: '/stores', label: 'Outlets', roles: 'staff' },
    ],
  },
  {
    group: 'Insights',
    items: [
      { to: '/audit-logs', label: 'Audit logs', roles: [...ALL, 'OUTLET_MANAGER'] },
    ],
  },
  {
    group: 'Settings',
    items: [
      { to: '/settings', label: 'Business & brand', roles: [...ALL, 'OUTLET_MANAGER'] },
    ],
  },
];

export const ASSIGNABLE_ROLES = [
  'SUPER_ADMIN', 'BUSINESS_OWNER', 'OUTLET_MANAGER', 'INVENTORY_STAFF',
  'ORDER_STAFF', 'SUPPORT_STAFF', 'FINANCE_STAFF',
];
const STAFF_ROLES = new Set(ASSIGNABLE_ROLES);

export const ALL_OUTLET_ROLES = new Set(ALL);

export function isAllOutlet(roles) {
  return (roles || []).some((r) => ALL_OUTLET_ROLES.has(r));
}

export function navFor(roles = []) {
  const rs = new Set(roles);
  return NAV.map((g) => ({
    ...g,
    items: g.items.filter((i) => {
      const allowed = i.roles === 'staff' ? roles.some((r) => STAFF_ROLES.has(r)) : i.roles.some((r) => rs.has(r));
      return allowed;
    }),
  })).filter((g) => g.items.length > 0);
}

export const ROLE_LABELS = {
  SUPER_ADMIN: 'Super admin',
  BUSINESS_OWNER: 'Business owner',
  OUTLET_MANAGER: 'Outlet manager',
  INVENTORY_STAFF: 'Inventory staff',
  ORDER_STAFF: 'Order staff',
  SUPPORT_STAFF: 'Support staff',
  FINANCE_STAFF: 'Finance staff',
  CUSTOMER: 'Customer',
};

export function roleLabel(code) {
  return ROLE_LABELS[code] || code;
}
