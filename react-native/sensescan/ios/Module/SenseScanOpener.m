#import "SenseScanOpener.h"

@import SenseScanScreens;

@implementation SenseScanOpener

+ (void)scanFromImage:(BOOL)fromImage
         returnAtOnce:(BOOL)returnAtOnce
               answer:(void (^)(NSDictionary<NSString *, id> *))answer
              failure:(void (^)(NSString *, NSString *))failure
{
  dispatch_async(dispatch_get_main_queue(), ^{
    [SenseScanScreens scanFromImage:fromImage returnAtOnce:returnAtOnce answer:answer failure:failure];
  });
}

+ (void)openSettings:(void (^)(void))opened failure:(void (^)(NSString *, NSString *))failure
{
  dispatch_async(dispatch_get_main_queue(), ^{
    [SenseScanScreens openSettingsWithOpened:opened failure:failure];
  });
}

@end
