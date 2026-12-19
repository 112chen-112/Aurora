-- Single-node development settings, inferred from the KV module.
CREATE KEYSPACE IF NOT EXISTS xiaohashu
WITH replication = {'class':'SimpleStrategy', 'replication_factor':1};
USE xiaohashu;
CREATE TABLE IF NOT EXISTS note_content (id uuid PRIMARY KEY, content text);
CREATE TABLE IF NOT EXISTS comment_content (
  note_id bigint, year_month text, content_id uuid, content text,
  PRIMARY KEY ((note_id, year_month), content_id)
);
