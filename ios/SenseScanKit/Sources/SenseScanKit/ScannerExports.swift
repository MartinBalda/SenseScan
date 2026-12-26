// What an app needs to bring its own reader to `ScanScreen`: it gets it with `import SenseScanKit`
// alone, although the scanner module declares it.
@_exported import enum SenseScanScanner.CodeReaders
@_exported import protocol SenseScanScanner.CodeReader
@_exported import struct SenseScanScanner.DetectedCode
