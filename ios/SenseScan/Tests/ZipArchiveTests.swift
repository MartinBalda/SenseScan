import Compression
import Foundation
@testable import SenseScan
@_spi(SenseScanApp) @testable import SenseScanKit
@_spi(SenseScanApp) @testable import SenseScanScanner
import XCTest

/// Builds small zip packages in memory for the document tests:
/// stored or deflated entries, with the local headers, the central directory and its end record.
enum TestZip {
    struct Entry {
        var name: String
        var bytes: Data
        var deflated = true
        /// General-purpose flags; bit 0 marks an encrypted entry.
        var flags: UInt16 = 0
    }

    static func make(_ entries: [Entry]) -> Data {
        var out = Data()
        var central = Data()
        for entry in entries {
            let offset = UInt32(out.count)
            let stored = entry.deflated ? deflate(entry.bytes) : entry.bytes
            let name = Data(entry.name.utf8)
            let method: UInt16 = entry.deflated ? 8 : 0
            out.append(le32(0x0403_4b50))
            out.append(le16(20)); out.append(le16(entry.flags)); out.append(le16(method))
            out.append(le16(0)); out.append(le16(0))
            out.append(le32(0)); out.append(le32(UInt32(stored.count))); out.append(le32(UInt32(entry.bytes.count)))
            out.append(le16(UInt16(name.count))); out.append(le16(0))
            out.append(name); out.append(stored)

            central.append(le32(0x0201_4b50))
            central.append(le16(20)); central.append(le16(20)); central.append(le16(entry.flags)); central.append(le16(method))
            central.append(le16(0)); central.append(le16(0))
            central.append(le32(0)); central.append(le32(UInt32(stored.count))); central.append(le32(UInt32(entry.bytes.count)))
            central.append(le16(UInt16(name.count))); central.append(le16(0)); central.append(le16(0))
            central.append(le16(0)); central.append(le16(0)); central.append(le32(0))
            central.append(le32(offset))
            central.append(name)
        }
        let centralOffset = UInt32(out.count)
        out.append(central)
        out.append(le32(0x0605_4b50))
        out.append(le16(0)); out.append(le16(0))
        out.append(le16(UInt16(entries.count))); out.append(le16(UInt16(entries.count)))
        out.append(le32(UInt32(central.count))); out.append(le32(centralOffset))
        out.append(le16(0))
        return out
    }

    /// Raw DEFLATE, the format of a zip entry with method 8.
    static func deflate(_ bytes: Data) -> Data {
        guard !bytes.isEmpty else { return Data() }
        let capacity = bytes.count + 1024
        var output = Data(count: capacity)
        let written = output.withUnsafeMutableBytes { (destination: UnsafeMutableRawBufferPointer) -> Int in
            bytes.withUnsafeBytes { (source: UnsafeRawBufferPointer) -> Int in
                compression_encode_buffer(destination.bindMemory(to: UInt8.self).baseAddress!, capacity,
                                          source.bindMemory(to: UInt8.self).baseAddress!, bytes.count,
                                          nil, COMPRESSION_ZLIB)
            }
        }
        return output.prefix(written)
    }

    private static func le16(_ value: UInt16) -> Data { withUnsafeBytes(of: value.littleEndian) { Data($0) } }
    private static func le32(_ value: UInt32) -> Data { withUnsafeBytes(of: value.littleEndian) { Data($0) } }
}

/// The package reader under the Office documents, as Android's use of `ZipFile`: entries are
/// looked up by name, never written out, and their sizes are measured while reading.
final class ZipArchiveTests: XCTestCase {
    private func text(_ value: String) -> Data { Data(value.utf8) }

    func testStoredAndDeflatedEntriesReadBack() throws {
        let data = TestZip.make([
            .init(name: "word/document.xml", bytes: text("<w:document/>")),
            .init(name: "word/media/image1.png", bytes: text("not really a png"), deflated: false),
        ])
        let archive = try ZipArchive.open(data, maxEntries: 100).get()
        XCTAssertEqual(archive.names, ["word/document.xml", "word/media/image1.png"])
        XCTAssertEqual(archive.read("word/document.xml", cap: 1000), text("<w:document/>"))
        XCTAssertEqual(archive.read("word/media/image1.png", cap: 1000), text("not really a png"))
        XCTAssertNil(archive.read("word/missing.xml", cap: 1000))
    }

    /// Android's `isSafeName`: folders, absolute names, `..` or `.` segments and backslashes are
    /// never offered, so a name cannot point anywhere but at its own entry.
    func testFoldersAndUnsafeNamesAreLeftOut() throws {
        let data = TestZip.make([
            .init(name: "Pictures/", bytes: Data()),
            .init(name: "../evil.png", bytes: text("x")),
            .init(name: "/abs.png", bytes: text("x")),
            .init(name: "a/./b.png", bytes: text("x")),
            .init(name: "a\\b.png", bytes: text("x")),
            .init(name: "Pictures/ok.png", bytes: text("x")),
        ])
        let archive = try ZipArchive.open(data, maxEntries: 100).get()
        XCTAssertEqual(archive.names, ["Pictures/ok.png"])
    }

    /// Android's zip-bomb guard: an entry that inflates past its cap is not read, however small it
    /// is compressed and whatever its header says.
    func testAnEntryOverItsCapIsNotRead() throws {
        let zeros = Data(count: 1_000_000)
        let data = TestZip.make([.init(name: "xl/media/image1.png", bytes: zeros)])
        XCTAssertLessThan(data.count, 10_000)
        let archive = try ZipArchive.open(data, maxEntries: 100).get()
        XCTAssertNil(archive.read("xl/media/image1.png", cap: 999_999))
        XCTAssertEqual(archive.read("xl/media/image1.png", cap: 1_000_000)?.count, 1_000_000)
    }

    func testAnEncryptedEntryIsNotRead() throws {
        let data = TestZip.make([.init(name: "ppt/media/image1.png", bytes: text("secret"), flags: 1)])
        let archive = try ZipArchive.open(data, maxEntries: 100).get()
        XCTAssertNil(archive.read("ppt/media/image1.png", cap: 1000))
    }

    /// Android's `maxEntries`: a package with more entries is refused before any is read.
    func testTooManyEntriesIsTooLarge() {
        let entries = (1 ... 5).map { TestZip.Entry(name: "Pictures/\($0).png", bytes: Data("x".utf8)) }
        XCTAssertEqual(ZipArchive.open(TestZip.make(entries), maxEntries: 4).failure, .tooLarge)
        XCTAssertNotNil(try? ZipArchive.open(TestZip.make(entries), maxEntries: 5).get())
    }

    func testWhatIsNotAZipIsUnreadable() {
        XCTAssertEqual(ZipArchive.open(Data(), maxEntries: 100).failure, .unreadable)
        XCTAssertEqual(ZipArchive.open(text("%PDF-1.7 hello"), maxEntries: 100).failure, .unreadable)
        let whole = TestZip.make([.init(name: "content.xml", bytes: text("<office/>"))])
        XCTAssertEqual(ZipArchive.open(whole.prefix(whole.count - 30), maxEntries: 100).failure, .unreadable)
    }
}

private extension Result {
    /// The failure, or nil on success.
    var failure: Failure? {
        if case .failure(let failure) = self { return failure }
        return nil
    }
}
