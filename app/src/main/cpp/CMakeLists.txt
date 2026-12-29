cmake_minimum_required(VERSION 3.22.1)
project(dora_llama LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Optional integration point for upstream llama.cpp:
# Place or symlink llama.cpp at app/src/main/cpp/llama.cpp and build with:
#   ./gradlew assembleDebug -PenableLlamaNative=true
set(LLAMA_CPP_DIR "${CMAKE_CURRENT_SOURCE_DIR}/llama.cpp")

if(EXISTS "${LLAMA_CPP_DIR}/CMakeLists.txt")
    set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
    set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
    add_subdirectory("${LLAMA_CPP_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/llama_build")
    add_library(dora_llama SHARED dora_llama_jni.cpp)
    target_compile_definitions(dora_llama PRIVATE DORA_HAS_LLAMA_CPP=1)
    target_include_directories(dora_llama PRIVATE "${LLAMA_CPP_DIR}/include" "${LLAMA_CPP_DIR}/ggml/include")
    target_link_libraries(dora_llama llama android log)
else()
    message(STATUS "llama.cpp source not found at ${LLAMA_CPP_DIR}; compiling bridge probe library only.")
    add_library(dora_llama SHARED dora_llama_jni.cpp)
    target_link_libraries(dora_llama android log)
endif()
