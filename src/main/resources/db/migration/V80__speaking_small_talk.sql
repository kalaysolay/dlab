-- Свободная беседа длиннее учебной ситуации: до 24 ответов вместо 8. Проверка из V67 создана без имени,
-- а PostgreSQL и H2 называют такие ограничения по-разному, поэтому переносим счётчик в колонку с именованным ограничением.
alter table speaking_sessions add column accepted_turns_next integer not null default 0;
update speaking_sessions set accepted_turns_next=accepted_turns;
alter table speaking_sessions drop column accepted_turns;
alter table speaking_sessions rename column accepted_turns_next to accepted_turns;
alter table speaking_sessions add constraint chk_speaking_sessions_accepted_turns check (accepted_turns between 0 and 40);
