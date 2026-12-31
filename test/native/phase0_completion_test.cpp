#include "phase0_completion.h"

#include <assert.h>

int main() {
    constexpr int64_t second = 1000000;
    assert(phase0_completion_result(false, 600, true, 30 * second,
                                    29 * second, 30) == 0);
    assert(phase0_completion_result(false, 100, true, 30 * second,
                                    4 * second, 30) == -9);
    assert(phase0_completion_result(false, 600, true, 10 * second,
                                    29 * second, 30) == -9);
    assert(phase0_completion_result(false, 0, false, 0, 0, 30) == -8);
    assert(phase0_completion_result(false, 600, false, 30 * second,
                                    29 * second, 30) == -2);
    assert(phase0_completion_result(true, 100, true, 30 * second,
                                    29 * second, 30) == -4);
    assert(phase0_completion_result(false, 9000, true, 300 * second,
                                    299 * second, 300) == 0);
    assert(phase0_completion_result(false, 54000, true, 1800 * second,
                                    1799 * second, 1800) == 0);
    assert(phase0_completion_result(false, 108000, true, 3600 * second,
                                    3596 * second, 3600) == 0);
    assert(phase0_completion_result(false, 108000, true, 3600 * second,
                                    3594 * second, 3600) == -9);
    assert(phase0_storage_limit_result(int64_t(768) * 1024 * 1024 - 1,
                                       int64_t(2) * 1024 * 1024 * 1024) == 0);
    assert(phase0_storage_limit_result(int64_t(768) * 1024 * 1024,
                                       int64_t(2) * 1024 * 1024 * 1024) == -10);
    assert(phase0_storage_limit_result(0, int64_t(1024) * 1024 * 1024 - 1) == -11);
    assert(phase0_storage_limit_result(-1, -1) == -11);
}
