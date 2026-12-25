package org.widelogic.droidtask;
interface ICpuService {
    String snapshot() = 0;
    String diagnostic() = 1;
    void destroy() = 16777114;
}
