require 'json'

package = JSON.parse(File.read(File.join(__dir__, 'package.json')))

# React Native finds the iPhone libraries by their podspec. It holds no code: this one is built only
# with Swift Package Manager, from ios/Package.swift, because SenseScan itself is a Swift package.
Pod::UI.warn 'react-native-sensescan needs Swift Package Manager: with CocoaPods it is not in the app.' if defined?(Pod::UI)

Pod::Spec.new do |s|
  s.name     = 'react-native-sensescan'
  s.version  = package['version']
  s.summary  = package['description']
  s.license  = package['license']
  s.homepage = 'https://github.com/MartinBalda/SenseScan'
  s.author   = 'SenseScan'
  s.source   = { :git => 'https://github.com/MartinBalda/SenseScan.git' }
  s.ios.deployment_target = '16.0'
end
