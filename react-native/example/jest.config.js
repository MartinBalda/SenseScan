module.exports = {
  preset: '@react-native/jest-preset',
  // The module's tests run here too: it has no packages of its own.
  roots: ['<rootDir>', '<rootDir>/../sensescan/src'],
  modulePaths: ['<rootDir>/node_modules'],
};
