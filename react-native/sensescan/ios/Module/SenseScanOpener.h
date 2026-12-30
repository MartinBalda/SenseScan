#import <Foundation/Foundation.h>

NS_ASSUME_NONNULL_BEGIN

/// SenseScan's screens for RNSenseScan.mm: Objective-C++ cannot import Swift, and Objective-C can.
/// It can be called from any thread, and answers on the main one.
@interface SenseScanOpener : NSObject

+ (void)scanFromImage:(BOOL)fromImage
         returnAtOnce:(BOOL)returnAtOnce
               answer:(void (^)(NSDictionary<NSString *, id> *answer))answer
              failure:(void (^)(NSString *code, NSString *message))failure;

+ (void)openSettings:(void (^)(void))opened failure:(void (^)(NSString *code, NSString *message))failure;

@end

NS_ASSUME_NONNULL_END
