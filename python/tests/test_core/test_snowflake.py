"""Tests for SnowflakeIdGenerator."""
from m42_core.common import SnowflakeIdGenerator


class TestSnowflakeIdGenerator:
    def test_generates_unique_ids(self):
        gen = SnowflakeIdGenerator(worker_id=1, datacenter_id=1)
        ids = set()
        for _ in range(100):
            id_val = gen.next_id()
            assert id_val not in ids
            ids.add(id_val)

    def test_ids_are_positive(self):
        gen = SnowflakeIdGenerator(worker_id=1, datacenter_id=1)
        for _ in range(10):
            assert gen.next_id() > 0

    def test_ids_are_monotonic(self):
        gen = SnowflakeIdGenerator(worker_id=1, datacenter_id=1)
        last = 0
        for _ in range(10):
            current = gen.next_id()
            assert current > last
            last = current
