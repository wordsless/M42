"""Tests for M42 Core StateMachine engine."""
import pytest
from m42_core.engine import StateMachine
from m42_core.state import State


class MockStateA(State):
    pass


class MockStateB(State):
    pass


class MockStateC(State):
    pass


class TestStateMachine:
    def test_register_and_execute(self):
        sm = StateMachine()
        results = []

        def handler_a(ctx):
            results.append("a")
            ctx["a_done"] = True

        sm.register(MockStateA, handler_a)
        sm.next([MockStateA], {"key": "value"})
        assert results == ["a"]

    def test_chain_multiple_states(self):
        sm = StateMachine()
        trace = []

        sm.register(MockStateA, lambda ctx: trace.append("A"))
        sm.register(MockStateB, lambda ctx: trace.append("B"))
        sm.register(MockStateC, lambda ctx: trace.append("C"))

        sm.next([MockStateA, MockStateB, MockStateC], {})
        assert trace == ["A", "B", "C"]

    def test_skip_unregistered_state(self):
        sm = StateMachine()
        sm.register(MockStateA, lambda ctx: None)
        # MockStateB is not registered — should be skipped without error
        sm.next([MockStateA, MockStateB], {})

    def test_unregister(self):
        sm = StateMachine()
        sm.register(MockStateA, lambda ctx: None)
        sm.unregister(MockStateA)
        # Should not raise
        sm.next([MockStateA], {})

    def test_last_result_returned(self):
        sm = StateMachine()
        sm.register(MockStateA, lambda ctx: "result_a")
        sm.register(MockStateB, lambda ctx: "result_b")
        result = sm.next([MockStateA, MockStateB], {})
        assert result == "result_b"

    def test_context_mutation(self):
        sm = StateMachine()
        sm.register(MockStateA, lambda ctx: ctx.update({"x": 1}))
        sm.register(MockStateB, lambda ctx: ctx.update({"y": ctx["x"] + 1}))
        ctx = {}
        sm.next([MockStateA, MockStateB], ctx)
        assert ctx["x"] == 1
        assert ctx["y"] == 2
