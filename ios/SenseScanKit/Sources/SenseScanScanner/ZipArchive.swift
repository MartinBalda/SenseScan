import Compression
import Foundation

/// A zip package read in memory, the container of docx, pptx,
/// xlsx, odt, ods and odp files, as Android's use of `ZipFile` in `DocumentReader.readArchive`.
/// Nothing is ever written out: entry names are only looked up, never used as paths. Sizes are
/// measured while inflating, never taken from the headers, so a zip bomb stops at its cap. Only
/// stored and deflated entries are read; zip64 packages and encrypted entries are not. The CRC is
/// not checked: a damaged image simply does not decode.
struct ZipArchive {
    private struct Entry {
        let method: UInt16
        let flags: UInt16
        let compressedSize: Int
        let localHeaderOffset: Int
    }

    private let data: Data
    private let entries: [String: Entry]

    /// The safe names of the files in the package (no folders), as Android's `isSafeName`.
    var names: Set<String> { Set(entries.keys) }

    /// The package's central directory; `.tooLarge` past `maxEntries`, `.unreadable` when the data
    /// is not a whole zip.
    static func open(_ data: Data, maxEntries: Int) -> Result<ZipArchive, DocumentFailure> {
        let bytes = Data(data)
        guard let end = endRecord(in: bytes) else { return .failure(.unreadable) }
        let count = Int(bytes.u16(at: end + 10) ?? 0)
        guard let size = bytes.u32(at: end + 12), let start = bytes.u32(at: end + 16),
              count != 0xFFFF, size != 0xFFFF_FFFF, start != 0xFFFF_FFFF
        else { return .failure(.unreadable) }
        if count > maxEntries { return .failure(.tooLarge) }
        var entries: [String: Entry] = [:]
        var offset = Int(start)
        for _ in 0 ..< count {
            guard bytes.u32(at: offset) == 0x0201_4b50,
                  let flags = bytes.u16(at: offset + 8), let method = bytes.u16(at: offset + 10),
                  let compressed = bytes.u32(at: offset + 20),
                  let nameLength = bytes.u16(at: offset + 28), let extraLength = bytes.u16(at: offset + 30),
                  let commentLength = bytes.u16(at: offset + 32), let local = bytes.u32(at: offset + 42),
                  let nameBytes = bytes.slice(at: offset + 46, count: Int(nameLength))
            else { return .failure(.unreadable) }
            if let name = String(data: nameBytes, encoding: .utf8), !name.hasSuffix("/"), isSafeName(name) {
                entries[name] = Entry(method: method, flags: flags, compressedSize: Int(compressed),
                                      localHeaderOffset: Int(local))
            }
            offset += 46 + Int(nameLength) + Int(extraLength) + Int(commentLength)
        }
        return .success(ZipArchive(data: bytes, entries: entries))
    }

    /// The entry's bytes, or nil when it is missing, encrypted, in another method, damaged, or
    /// bigger than `cap` once inflated.
    func read(_ name: String, cap: Int) -> Data? {
        guard let entry = entries[name], entry.flags & 1 == 0,
              data.u32(at: entry.localHeaderOffset) == 0x0403_4b50,
              let nameLength = data.u16(at: entry.localHeaderOffset + 26),
              let extraLength = data.u16(at: entry.localHeaderOffset + 28),
              let stored = data.slice(at: entry.localHeaderOffset + 30 + Int(nameLength) + Int(extraLength),
                                      count: entry.compressedSize)
        else { return nil }
        switch entry.method {
        case 0: return stored.count <= cap ? Data(stored) : nil
        case 8: return ZipArchive.inflate(Data(stored), cap: cap)
        default: return nil
        }
    }

    /// Android's `ArchiveImagePlan.isSafeName`: no absolute name, no `..` or `.` segment, no
    /// backslash or NUL.
    static func isSafeName(_ name: String) -> Bool {
        if name.isEmpty || name.hasPrefix("/") || name.contains("\\") || name.contains("\u{0}") { return false }
        return !name.split(separator: "/", omittingEmptySubsequences: false).contains { $0 == ".." || $0 == "." }
    }

    /// The end-of-central-directory record, searched from the end past a comment of up to 64 KB.
    private static func endRecord(in bytes: Data) -> Int? {
        guard bytes.count >= 22 else { return nil }
        let lowest = max(0, bytes.count - 22 - 65_535)
        var offset = bytes.count - 22
        while offset >= lowest {
            if bytes.u32(at: offset) == 0x0605_4b50 { return offset }
            offset -= 1
        }
        return nil
    }

    /// Raw DEFLATE inflated in chunks, stopping as soon as the output passes `cap`.
    static func inflate(_ input: Data, cap: Int) -> Data? {
        guard !input.isEmpty else { return nil }
        let stream = UnsafeMutablePointer<compression_stream>.allocate(capacity: 1)
        defer { stream.deallocate() }
        guard compression_stream_init(stream, COMPRESSION_STREAM_DECODE, COMPRESSION_ZLIB) == COMPRESSION_STATUS_OK
        else { return nil }
        defer { compression_stream_destroy(stream) }
        let chunk = 64 * 1024
        let buffer = UnsafeMutablePointer<UInt8>.allocate(capacity: chunk)
        defer { buffer.deallocate() }
        return input.withUnsafeBytes { (source: UnsafeRawBufferPointer) -> Data? in
            guard let base = source.bindMemory(to: UInt8.self).baseAddress else { return nil }
            stream.pointee.src_ptr = base
            stream.pointee.src_size = input.count
            var output = Data()
            while true {
                stream.pointee.dst_ptr = buffer
                stream.pointee.dst_size = chunk
                let status = compression_stream_process(stream, Int32(COMPRESSION_STREAM_FINALIZE.rawValue))
                let produced = chunk - stream.pointee.dst_size
                if output.count + produced > cap { return nil }
                output.append(buffer, count: produced)
                switch status {
                case COMPRESSION_STATUS_END:
                    return output
                case COMPRESSION_STATUS_OK:
                    // No progress with nothing left to read: the stream is cut short.
                    if produced == 0 && stream.pointee.src_size == 0 { return nil }
                default:
                    return nil
                }
            }
        }
    }
}

private extension Data {
    /// The bytes at `offset`, counted from the start of the data, or nil past its end.
    func slice(at offset: Int, count: Int) -> Data? {
        guard offset >= 0, count >= 0, offset <= self.count - count else { return nil }
        let start = startIndex + offset
        return self[start ..< start + count]
    }

    func u16(at offset: Int) -> UInt16? {
        guard let bytes = slice(at: offset, count: 2) else { return nil }
        return UInt16(bytes[bytes.startIndex]) | UInt16(bytes[bytes.startIndex + 1]) << 8
    }

    func u32(at offset: Int) -> UInt32? {
        guard let bytes = slice(at: offset, count: 4) else { return nil }
        return (0 ..< 4).reduce(UInt32(0)) { value, index in value | UInt32(bytes[bytes.startIndex + index]) << (8 * index) }
    }
}
