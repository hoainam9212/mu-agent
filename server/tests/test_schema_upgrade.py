"""Database thật đã có dữ liệu: mở bằng mã mới chỉ thêm bảng, không đụng dữ liệu cũ."""

from datetime import datetime

from sqlalchemy import create_engine, inspect, text
from sqlalchemy.dialects import postgresql
from sqlalchemy.engine.mock import MockConnection

from vaohang.models import Base, make_sessionmaker

NEW = {"web_push_subscriptions", "web_push_settings", "scheduled_pushes"}


def test_old_database_gains_tables_and_keeps_data(tmp_path):
    url = f"sqlite:///{(tmp_path / 'old.db').as_posix()}"
    engine = create_engine(url)
    old = [t for t in Base.metadata.sorted_tables if t.name not in NEW]
    Base.metadata.create_all(engine, tables=old)
    with engine.begin() as db:
        db.execute(text("insert into users (nickname, token_hash, fcm_token, created_at) values ('Bình','h','tok',:t)"),
                   {"t": datetime(2026, 10, 1)})
    columns = {t.name: [c["name"] for c in inspect(engine).get_columns(t.name)] for t in old}

    for _ in range(2):  # khởi động lại lần nữa cũng không sao
        sessions = make_sessionmaker(url)
        with sessions() as db:
            assert db.execute(text("select nickname, token_hash, fcm_token from users")).all() == [("Bình", "h", "tok")]
        sessions.kw["bind"].dispose()
    now = inspect(engine)
    assert set(now.get_table_names()) == set(columns) | NEW
    assert {name: [c["name"] for c in now.get_columns(name)] for name in columns} == columns
    engine.dispose()


def test_new_tables_turn_on_row_level_security_on_postgres():
    statements = []
    dialect = postgresql.dialect()
    engine = MockConnection(dialect, lambda sql, *_, **__: statements.append(str(sql.compile(dialect=dialect)).strip()))
    Base.metadata.create_all(engine, checkfirst=False)
    assert {s.split()[2] for s in statements if s.endswith("ENABLE ROW LEVEL SECURITY")} == NEW
