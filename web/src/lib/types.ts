export type Role = 'admin' | 'trader' | 'staff';

export interface Mandi {
  id: number;
  name: string;
  location: string | null;
}

export interface User {
  id: number;
  username: string;
  full_name: string;
  email: string | null;
  phone: string | null;
  role: Role;
  is_active: boolean;
  last_login_at: string | null;
  created_at: string;
  updated_at: string;
  version: number;
  mandis: Mandi[];
}

export interface TokenResponse {
  access_token: string;
  expires_in: number;
  user: User;
}

export interface DeductionRule {
  min_kg: number;
  max_kg: number;
  deduct_kg: number;
}

export interface RoundoffBand {
  from_decimal: number;
  to_decimal: number;
  target: number;
}

export interface Commodity {
  id: number;
  mandi_id: number;
  name: string;
  rate_unit_kg: number | null;
  min_weight_kg: number | null;
  max_weight_kg: number | null;
  commission_pct: number;
  user_fee_pct: number;
  gst_enabled: boolean;
  hsn_code: string | null;
  gst_rate_pct: number | null;
  bill_prefix: string | null;
  deduction_enabled: boolean;
  roundoff_enabled: boolean;
  hamali_enabled: boolean;
  hamali_rate_per_bag: number | null;
  deduction_rules: DeductionRule[];
  roundoff_bands: RoundoffBand[];
  version: number;
  created_at: string;
  updated_at: string;
}

export interface CommodityStats {
  commodities: number;
  with_hsn: number;
  deduction_enabled: number;
  hamali_enabled: number;
}

export interface Activity {
  id: number;
  action: string;
  entity_type: string;
  entity_id: number | null;
  summary: string;
  client: string | null;
  user_name: string | null;
  created_at: string;
}

export interface Dashboard {
  user: User;
  mandi: Mandi | null;
  totals: Record<string, number>;
  activity_by_day: { date: string; label: string; count: number }[];
  profiles_by_role: { role: Role; count: number }[];
  commodity_config: { key: string; label: string; count: number }[];
  recent_activity: Activity[];
}

export interface RealtimeEvent {
  id: string;
  type: string;
  entity: 'commodity' | 'user' | 'mandi';
  entity_id: number | null;
  mandi_id: number | null;
  version: number | null;
  origin: string | null;
  actor_id: number | null;
  ts: string;
}
