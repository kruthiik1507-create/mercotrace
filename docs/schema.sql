\restrict y33swSo7zlRfCnj1eXDeTkeakXcjcyLvIkYOXYpnBPFqByhbSj7eN02Ih6qb5nr
CREATE TABLE public.activity_log (
    id integer NOT NULL,
    user_id integer,
    mandi_id integer,
    action character varying(40) NOT NULL,
    entity_type character varying(20) NOT NULL,
    entity_id integer,
    summary character varying(255) NOT NULL,
    client character varying(20),
    created_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE SEQUENCE public.activity_log_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.activity_log_id_seq OWNED BY public.activity_log.id;
CREATE TABLE public.alembic_version (
    version_num character varying(32) NOT NULL
);
CREATE TABLE public.commodities (
    id integer NOT NULL,
    mandi_id integer NOT NULL,
    name character varying(60) NOT NULL,
    rate_unit_kg numeric(10,3),
    min_weight_kg numeric(12,3),
    max_weight_kg numeric(12,3),
    commission_pct numeric(5,2) NOT NULL,
    user_fee_pct numeric(5,2) NOT NULL,
    gst_enabled boolean NOT NULL,
    hsn_code character varying(8),
    gst_rate_pct numeric(5,2),
    bill_prefix character varying(6),
    deduction_enabled boolean NOT NULL,
    roundoff_enabled boolean NOT NULL,
    hamali_enabled boolean NOT NULL,
    hamali_rate_per_bag numeric(10,2),
    version integer NOT NULL,
    updated_by_id integer,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_commodity_commission CHECK (((commission_pct >= (0)::numeric) AND (commission_pct <= (100)::numeric))),
    CONSTRAINT ck_commodity_rate_unit CHECK (((rate_unit_kg IS NULL) OR (rate_unit_kg > (0)::numeric))),
    CONSTRAINT ck_commodity_user_fee CHECK (((user_fee_pct >= (0)::numeric) AND (user_fee_pct <= (100)::numeric)))
);
CREATE SEQUENCE public.commodities_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.commodities_id_seq OWNED BY public.commodities.id;
CREATE TABLE public.commodity_deduction_rules (
    id integer NOT NULL,
    commodity_id integer NOT NULL,
    "position" integer NOT NULL,
    min_kg numeric(12,3) NOT NULL,
    max_kg numeric(12,3) NOT NULL,
    deduct_kg numeric(10,3) NOT NULL
);
CREATE SEQUENCE public.commodity_deduction_rules_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.commodity_deduction_rules_id_seq OWNED BY public.commodity_deduction_rules.id;
CREATE TABLE public.commodity_roundoff_bands (
    id integer NOT NULL,
    commodity_id integer NOT NULL,
    "position" integer NOT NULL,
    from_decimal numeric(4,2) NOT NULL,
    to_decimal numeric(4,2) NOT NULL,
    target numeric(4,2) NOT NULL
);
CREATE SEQUENCE public.commodity_roundoff_bands_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.commodity_roundoff_bands_id_seq OWNED BY public.commodity_roundoff_bands.id;
CREATE TABLE public.mandis (
    id integer NOT NULL,
    name character varying(80) NOT NULL,
    location character varying(120),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);
CREATE SEQUENCE public.mandis_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.mandis_id_seq OWNED BY public.mandis.id;
CREATE TABLE public.refresh_tokens (
    id integer NOT NULL,
    user_id integer NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    client character varying(20)
);
CREATE SEQUENCE public.refresh_tokens_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.refresh_tokens_id_seq OWNED BY public.refresh_tokens.id;
CREATE TABLE public.user_mandis (
    user_id integer NOT NULL,
    mandi_id integer NOT NULL
);
CREATE TABLE public.users (
    id integer NOT NULL,
    username character varying(40) NOT NULL,
    full_name character varying(120) NOT NULL,
    email character varying(254),
    phone character varying(15),
    role character varying(10) NOT NULL,
    is_active boolean NOT NULL,
    password_hash character varying(255) NOT NULL,
    last_login_at timestamp with time zone,
    version integer NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT ck_users_role CHECK (((role)::text = ANY ((ARRAY['admin'::character varying, 'trader'::character varying, 'staff'::character varying])::text[])))
);
CREATE SEQUENCE public.users_id_seq
    AS integer
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;
ALTER SEQUENCE public.users_id_seq OWNED BY public.users.id;
ALTER TABLE ONLY public.activity_log ALTER COLUMN id SET DEFAULT nextval('public.activity_log_id_seq'::regclass);
ALTER TABLE ONLY public.commodities ALTER COLUMN id SET DEFAULT nextval('public.commodities_id_seq'::regclass);
ALTER TABLE ONLY public.commodity_deduction_rules ALTER COLUMN id SET DEFAULT nextval('public.commodity_deduction_rules_id_seq'::regclass);
ALTER TABLE ONLY public.commodity_roundoff_bands ALTER COLUMN id SET DEFAULT nextval('public.commodity_roundoff_bands_id_seq'::regclass);
ALTER TABLE ONLY public.mandis ALTER COLUMN id SET DEFAULT nextval('public.mandis_id_seq'::regclass);
ALTER TABLE ONLY public.refresh_tokens ALTER COLUMN id SET DEFAULT nextval('public.refresh_tokens_id_seq'::regclass);
ALTER TABLE ONLY public.users ALTER COLUMN id SET DEFAULT nextval('public.users_id_seq'::regclass);
ALTER TABLE ONLY public.activity_log
    ADD CONSTRAINT activity_log_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.alembic_version
    ADD CONSTRAINT alembic_version_pkc PRIMARY KEY (version_num);
ALTER TABLE ONLY public.commodities
    ADD CONSTRAINT commodities_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.commodity_deduction_rules
    ADD CONSTRAINT commodity_deduction_rules_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.commodity_roundoff_bands
    ADD CONSTRAINT commodity_roundoff_bands_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.mandis
    ADD CONSTRAINT mandis_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_token_hash_key UNIQUE (token_hash);
ALTER TABLE ONLY public.user_mandis
    ADD CONSTRAINT user_mandis_pkey PRIMARY KEY (user_id, mandi_id);
ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);
CREATE INDEX ix_activity_log_created_at ON public.activity_log USING btree (created_at);
CREATE INDEX ix_activity_log_mandi_id ON public.activity_log USING btree (mandi_id);
CREATE INDEX ix_activity_log_user_id ON public.activity_log USING btree (user_id);
CREATE INDEX ix_commodities_mandi_id ON public.commodities USING btree (mandi_id);
CREATE INDEX ix_commodity_deduction_rules_commodity_id ON public.commodity_deduction_rules USING btree (commodity_id);
CREATE INDEX ix_commodity_roundoff_bands_commodity_id ON public.commodity_roundoff_bands USING btree (commodity_id);
CREATE INDEX ix_refresh_tokens_user_id ON public.refresh_tokens USING btree (user_id);
CREATE UNIQUE INDEX uq_commodity_mandi_name ON public.commodities USING btree (mandi_id, lower((name)::text));
CREATE UNIQUE INDEX uq_commodity_mandi_prefix ON public.commodities USING btree (mandi_id, bill_prefix) WHERE (bill_prefix IS NOT NULL);
CREATE UNIQUE INDEX uq_mandis_name_lower ON public.mandis USING btree (lower((name)::text));
CREATE UNIQUE INDEX uq_users_email_lower ON public.users USING btree (lower((email)::text)) WHERE (email IS NOT NULL);
CREATE UNIQUE INDEX uq_users_username_lower ON public.users USING btree (lower((username)::text));
ALTER TABLE ONLY public.activity_log
    ADD CONSTRAINT activity_log_mandi_id_fkey FOREIGN KEY (mandi_id) REFERENCES public.mandis(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.activity_log
    ADD CONSTRAINT activity_log_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE SET NULL;
ALTER TABLE ONLY public.commodities
    ADD CONSTRAINT commodities_mandi_id_fkey FOREIGN KEY (mandi_id) REFERENCES public.mandis(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.commodities
    ADD CONSTRAINT commodities_updated_by_id_fkey FOREIGN KEY (updated_by_id) REFERENCES public.users(id) ON DELETE SET NULL;
ALTER TABLE ONLY public.commodity_deduction_rules
    ADD CONSTRAINT commodity_deduction_rules_commodity_id_fkey FOREIGN KEY (commodity_id) REFERENCES public.commodities(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.commodity_roundoff_bands
    ADD CONSTRAINT commodity_roundoff_bands_commodity_id_fkey FOREIGN KEY (commodity_id) REFERENCES public.commodities(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.user_mandis
    ADD CONSTRAINT user_mandis_mandi_id_fkey FOREIGN KEY (mandi_id) REFERENCES public.mandis(id) ON DELETE CASCADE;
ALTER TABLE ONLY public.user_mandis
    ADD CONSTRAINT user_mandis_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;
\unrestrict y33swSo7zlRfCnj1eXDeTkeakXcjcyLvIkYOXYpnBPFqByhbSj7eN02Ih6qb5nr
