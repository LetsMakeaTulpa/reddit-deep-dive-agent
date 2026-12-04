import main


def test_agent_exports():
    assert main.agent is not None


def test_agent_name():
    assert main.agent.name == "reddit-deep-dive"


def test_agent_model():
    assert main.agent.model == "mistral-large-4"
