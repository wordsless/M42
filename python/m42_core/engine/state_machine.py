import logging
from typing import Any, Callable
from collections.abc import Sequence

from ..state.state import State

logger = logging.getLogger(__name__)


class StateMachine:
    """Generic state machine for orchestrating RAG pipelines.

    Registers handler functions keyed by State types, then executes
    them in sequence. Each handler receives the shared context map
    and returns nothing (side-effects mutate the context).
    """

    def __init__(self):
        self._handlers: dict[type[State], Callable[[dict[str, Any]], Any]] = {}

    def register(self, state_type: type[State], handler: Callable[[dict[str, Any]], Any]):
        """Register a handler function for a given State type."""
        self._handlers[state_type] = handler
        logger.debug("Registered handler for state: %s", state_type.__name__)

    def next(self, states: Sequence[type[State]], context: dict[str, Any]) -> Any:
        """Execute all registered handlers for the given state types in order.

        Returns the result of the last handler executed.
        """
        result = None
        for state_type in states:
            handler = self._handlers.get(state_type)
            if handler is None:
                logger.warning("No handler registered for state: %s", state_type.__name__)
                continue
            logger.debug("Executing handler for state: %s", state_type.__name__)
            result = handler(context)
        return result

    def unregister(self, state_type: type[State]):
        """Remove a handler registration."""
        self._handlers.pop(state_type, None)
        logger.debug("Unregistered handler for state: %s", state_type.__name__)
