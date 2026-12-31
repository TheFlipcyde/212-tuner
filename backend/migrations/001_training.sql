create table if not exists installs (
  install_id text primary key,
  secret_hash text not null,
  created_at timestamptz not null default now(),
  deleted_at timestamptz
);

create table if not exists slots (
  slot_id text primary key,
  install_id text not null,
  client_id text,
  kind text not null,
  bytes integer not null,
  metadata jsonb not null,
  payload bytea,
  created_at timestamptz not null default now(),
  completed_at timestamptz
);

create index if not exists slots_install_idx on slots (install_id);
