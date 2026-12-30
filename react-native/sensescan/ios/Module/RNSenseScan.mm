#import <SenseScanSpec/SenseScanSpec.h>

#import "SenseScanOpener.h"

/// The native side of NativeSenseScan.ts on iPhone.
@interface RNSenseScan : NSObject <NativeSenseScanSpec>
@end

@implementation RNSenseScan

+ (NSString *)moduleName
{
  return @"SenseScan";
}

- (std::shared_ptr<facebook::react::TurboModule>)getTurboModule:
    (const facebook::react::ObjCTurboModule::InitParams &)params
{
  return std::make_shared<facebook::react::NativeSenseScanSpecJSI>(params);
}

- (void)scanWithCamera:(BOOL)returnAtOnce resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [self open:NO returnAtOnce:returnAtOnce resolve:resolve reject:reject];
}

- (void)scanFromImage:(BOOL)returnAtOnce resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [self open:YES returnAtOnce:returnAtOnce resolve:resolve reject:reject];
}

- (void)openSettings:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [SenseScanOpener openSettings:^{ resolve(nil); }
                        failure:^(NSString *code, NSString *message) { reject(code, message, nil); }];
}

- (void)open:(BOOL)fromImage
                returnAtOnce:(BOOL)returnAtOnce
                     resolve:(RCTPromiseResolveBlock)resolve
                      reject:(RCTPromiseRejectBlock)reject
{
  [SenseScanOpener scanFromImage:fromImage
                    returnAtOnce:returnAtOnce
                          answer:^(NSDictionary<NSString *, id> *answer) { resolve(answer); }
                         failure:^(NSString *code, NSString *message) { reject(code, message, nil); }];
}

@end
