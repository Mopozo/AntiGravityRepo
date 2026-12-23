package agent.agentLib.RNG;

import agent.agentLib.yml.AgentYaml;

public interface RNGCodec<T> {
    void write(AgentYaml yaml, String path, T value);
    T read(AgentYaml yaml, String path);
}
