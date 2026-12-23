package com.chouaibe.simclean;

interface IShellService {
    void destroy() = 16777114;
    int runCommand(String command) = 1;
    String runCommandWithOutput(String command) = 2;
    String setSimEnabled(int subId, boolean enabled) = 3;
}
