import json
from datetime import date, time

from pipeline.characters import load_characters
from pipeline.emit import characters_json, entries_json, entry_to_dict
from pipeline.model import Block, Entry, Span


def sample(order=0, eid="1893-05-03-jonathan_harker-01"):
    return Entry(id=eid, chapter=1, order=order, type="diary", author="jonathan_harker",
                 date=date(1893, 5, 3), time=time(20, 35), time_estimated=False, place="Bistritz",
                 header="JONATHAN HARKER’S JOURNAL",
                 blocks=[Block("para", (Span("3 May. Bistritz.", True), Span("—Left Munich")), 1)])


def test_entry_to_dict_matches_schema():
    assert entry_to_dict(sample()) == {
        "id": "1893-05-03-jonathan_harker-01", "chapter": 1, "order": 0, "type": "diary",
        "author": "jonathan_harker", "recipient": None, "date": "1893-05-03", "time": "20:35",
        "timeEstimated": False, "place": "Bistritz", "header": "JONATHAN HARKER’S JOURNAL",
        "headerNamesParties": False, "body": [{"role": "para", "spans": [{"text": "3 May. Bistritz.", "italic": True},
                                            {"text": "—Left Munich", "italic": False}]}],
    }


def test_undated_is_emitted_only_where_true():
    e = sample()
    assert "undated" not in entry_to_dict(e)
    e.undated = True
    assert entry_to_dict(e)["undated"] is True


def test_repeats_are_emitted_only_where_marked():
    e = sample()
    e.blocks.append(Block("para", (Span("More."),), 1))
    e.blocks[0] = Block("para", e.blocks[0].spans, 1, repeats=(0, 17))
    body = entry_to_dict(e)["body"]
    assert body[0]["repeats"] == [0, 17]
    assert "repeats" not in body[1]


def test_entries_json_is_sorted_by_order_and_stable():
    text = entries_json([sample(1, "b"), sample(0, "a")])
    assert [e["id"] for e in json.loads(text)] == ["a", "b"]
    assert text.endswith("\n") and "’" in text
    assert text == entries_json([sample(0, "a"), sample(1, "b")])


def test_characters_json():
    chars = load_characters("lucy:\n  name: Lucy Westenra\n  short: Lucy\n  aliases: [lucy]\n")
    assert json.loads(characters_json(chars)) == [{"id": "lucy", "name": "Lucy Westenra", "short": "Lucy"}]


def test_an_earlier_name_is_emitted_with_the_entry_that_ends_it():
    chars = load_characters("mina:\n  name: Mina Harker\n  short: Mina\n"
                            "  earlier: {name: Mina Murray, until: 1893-08-24-mina-01}\n")
    assert json.loads(characters_json(chars)) == [
        {"id": "mina", "name": "Mina Harker", "short": "Mina",
         "earlier": {"name": "Mina Murray", "until": "1893-08-24-mina-01"}}]
