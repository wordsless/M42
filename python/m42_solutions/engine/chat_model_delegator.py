"""LLM Delegator — wraps LangChain for M42's ChatModelGenerateService interface."""
from m42_core import ChatModelGenerateService, GenerationParams
from langchain_openai import ChatOpenAI
from langchain.schema import HumanMessage, SystemMessage, AIMessage


class ChatModelDelegator(ChatModelGenerateService):
    """Delegates LLM calls to LangChain's ChatOpenAI."""

    def __init__(self, api_key: str = "", base_url: str = "", model: str = "gpt-4o"):
        self._llm = ChatOpenAI(
            api_key=api_key,
            base_url=base_url,
            model=model,
        )

    def generate(self, prompt: str, params: GenerationParams | None = None) -> str:
        params = params or GenerationParams()
        self._llm.temperature = params.temperature
        self._llm.max_tokens = params.max_tokens
        result = self._llm.invoke([HumanMessage(content=prompt)])
        return result.content

    def generate_with_messages(
        self, messages: list[dict[str, str]], params: GenerationParams | None = None
    ) -> str:
        params = params or GenerationParams()
        self._llm.temperature = params.temperature
        self._llm.max_tokens = params.max_tokens
        role_map = {
            "system": SystemMessage,
            "user": HumanMessage,
            "assistant": AIMessage,
        }
        langchain_messages = [
            role_map.get(m["role"], HumanMessage)(content=m["content"])
            for m in messages
        ]
        result = self._llm.invoke(langchain_messages)
        return result.content
