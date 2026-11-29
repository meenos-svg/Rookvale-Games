-- Rookvale: leaderboards.
--
-- Run this ONCE in the Supabase SQL Editor (safe to re-run).
-- Adds rv_leaderboard(kind, limit), which the app calls to show the top heroes by:
--   'level'  : character level (ties broken by total XP)
--   'feats'  : achievements claimed (npcProgress keys starting with "ach:")
--   'bosses' : different bosses slain (questFlags keys starting with "slain_")
-- Admin characters are left out. Only names, vocation, level and the score are returned
-- (never PINs or full saves).

create or replace function public.rv_leaderboard(p_kind text default 'level', p_limit int default 50)
returns table (rank int, character_name text, vocation text, level int, score bigint)
language sql
stable
security definer
set search_path = public
as $$
    with scored as (
        select
            p.character_name,
            coalesce(p.save_data->>'vocationName', 'ADVENTURER') as vocation,
            coalesce((p.save_data->>'level')::int, 1) as level,
            coalesce((p.save_data->>'xp')::bigint, 0) as xp,
            case lower(coalesce(p_kind, 'level'))
                when 'feats' then (
                    select count(*) from jsonb_each_text(coalesce(p.save_data->'npcProgress', '{}'::jsonb)) e
                    where e.key like 'ach:%' and e.value <> '0'
                )
                when 'bosses' then (
                    select count(*) from jsonb_each_text(coalesce(p.save_data->'questFlags', '{}'::jsonb)) e
                    where e.key like 'slain\_%' and e.value = 'true'
                )
                else coalesce((p.save_data->>'level')::bigint, 1)
            end as score
        from public.players p
        where coalesce(p.is_admin, false) = false
          and p.save_data is not null
          and coalesce(trim(p.character_name), '') <> ''
    )
    select
        (row_number() over (order by s.score desc, s.xp desc, s.character_name))::int as rank,
        s.character_name, s.vocation, s.level, s.score
    from scored s
    where s.score > 0
    order by s.score desc, s.xp desc, s.character_name
    limit greatest(1, least(coalesce(p_limit, 50), 100));
$$;

revoke all on function public.rv_leaderboard(text, int) from public;
grant execute on function public.rv_leaderboard(text, int) to anon, authenticated;
