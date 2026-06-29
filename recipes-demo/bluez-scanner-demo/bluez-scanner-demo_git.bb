SUMMARY = "Flutter BLE Scanner - bluez_native example"
DESCRIPTION = "Flutter BLE scanner example app using bluez_native native library"

HOMEPAGE = "https://github.com/jaydon2020/bluez_native"
LICENSE = "CLOSED"

SECTION = "graphics"

# Force precise destsuffix destinations so paths are completely predictable
SRC_URI = " \
    git://github.com/jaydon2020/bluez_native.git;protocol=https;branch=main;name=bluez;destsuffix=bluez_src \
    git://github.com/Kistler-Group/sdbus-cpp.git;protocol=https;branch=master;name=sdbus;destsuffix=bluez_src/native/third_party/sdbus-cpp \
"

SRCREV_FORMAT = "bluez_sdbus"
SRCREV_bluez = "${AUTOREV}"
SRCREV_sdbus = "28b78822cfc5fbec4bd9906168493e9985f586ed"

# Point S directly to where the Flutter app lives inside bluez_src
S = "${UNPACKDIR}/bluez_src/example/flutter_ble_scanner"

inherit flutter-app agl-app pkgconfig

DEPENDS += " \
    glib-2.0 \
    dbus \
    bluez5 \
    pkgconfig-native \
    cmake-native \
    ninja-native \
"

RDEPENDS:${PN} += " \
    bluez5 \
"

PUBSPEC_APPNAME = "flutter_ble_scanner"
PUBSPEC_IGNORE_LOCKFILE = "1"

FLUTTER_APPLICATION_INSTALL_PREFIX = "/usr/share/flutter"

AGL_APP_TEMPLATE = "agl-app-flutter"
AGL_APP_NAME = "BLE Scanner"
AGL_APP_ID = "flutter_ble_scanner"

do_fix_pubspec() {
    # Copy the bluez_native Dart package into the app directory
    mkdir -p ${S}/local_bluez_nc
    cp -rf ${UNPACKDIR}/bluez_src/lib           ${S}/local_bluez_nc/
    cp -f  ${UNPACKDIR}/bluez_src/pubspec.yaml  ${S}/local_bluez_nc/

    # Point pubspec.yaml to the local copy instead of path: ../..
    sed -i "s|path: \.\./\.\.|path: ./local_bluez_nc|g" ${S}/pubspec.yaml

    rm -rf ${S}/.dart_tool
}

addtask do_fix_pubspec before do_archive_pub_cache after do_patch

do_compile_native() {
    export CXX="${CXX} ${CXXFLAGS} ${LDFLAGS}"
    export CC="${CC} ${CFLAGS} ${LDFLAGS}"
    export PKG_CONFIG_PATH="${PKG_CONFIG_DIR}:${PKG_CONFIG_PATH}"

    cd ${UNPACKDIR}/bluez_src

    cmake -B build native/ -GNinja \
        -DCMAKE_BUILD_TYPE=Release \
        -DCMAKE_SYSROOT=${STAGING_DIR_TARGET}

    cmake --build build --target bluez_nc --parallel ${@oe.utils.parallel_make_argument(d, '-j %d')}
}

addtask do_compile_native before do_compile after do_configure

do_install:append() {
    install -d ${D}${libdir}

    install -m 0755 ${UNPACKDIR}/bluez_src/lib/libbluez_nc.so ${D}${libdir}/

    install -d ${D}${bindir}
    cat > ${D}${bindir}/flutter-ble-scanner << 'EOF'
#!/bin/sh
export BLUEZ_NC_LIB=/usr/lib/libbluez_nc.so
exec /usr/share/flutter/flutter_ble_scanner/flutter_ble_scanner "$@"
EOF
    chmod 0755 ${D}${bindir}/flutter-ble-scanner
}

FILES_SOLIBSDEV = ""
FILES:${PN} += " \
    ${libdir}/libbluez_nc.so* \
    ${bindir}/flutter-ble-scanner \
"

INSANE_SKIP:${PN}-dbg += "buildpaths"
