cmake_minimum_required(VERSION 3.22.1)
project(nativeprocessing)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Locate OpenCV. Requires OpenCV_DIR to be set to Android SDK native/jni
find_package(OpenCV REQUIRED)

message(STATUS "OpenCV libraries: ${OpenCV_LIBS}")
message(STATUS "OpenCV include dirs: ${OpenCV_INCLUDE_DIRS}")

add_library(native-lib SHARED
	src/main/cpp/native-lib.cpp)

target_include_directories(native-lib PRIVATE
	${OpenCV_INCLUDE_DIRS})

find_library(log-lib log)
find_library(android-lib android)
find_library(jnigraphics-lib jnigraphics)
find_library(glesv2-lib GLESv2)

target_link_libraries(native-lib
	${OpenCV_LIBS}
	${log-lib}
	${android-lib}
	${jnigraphics-lib}
	${glesv2-lib})


