const path = require('path');
const {getDefaultConfig, mergeConfig} = require('@react-native/metro-config');

// The module is next to this app, not downloaded, so Metro has to be told where it is, and that
// it uses this app's React Native.
module.exports = mergeConfig(getDefaultConfig(__dirname), {
  watchFolders: [path.resolve(__dirname, '../sensescan')],
  resolver: {
    nodeModulesPaths: [path.resolve(__dirname, 'node_modules')],
  },
});
